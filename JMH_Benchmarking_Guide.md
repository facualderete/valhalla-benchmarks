# JMH Benchmarking Guide for the Valhalla Experiments

This guide explains how to read and reason about the JMH benchmarks used in this project.

## Mental model

JMH does **not** simply call a method once and measure it with a stopwatch.

Instead, it repeatedly executes the benchmark, warms up the JVM and JIT compiler, performs multiple measurement iterations, can restart the benchmark in fresh JVM processes, and reports statistical results.

That matters especially on the JVM because code may move through several execution tiers:

```text
bytecode
   ↓
interpreter
   ↓
C1 compilation
   ↓
C2 compilation
   ↓
optimized native code
```

A benchmark that measures too early may partly measure JVM startup or compilation rather than steady-state execution.

---

## Benchmark configuration used in this project

```java
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 10, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(value = 3, jvmArgsAppend = "--enable-preview")
@State(Scope.Thread)
```

### `@BenchmarkMode(Mode.AverageTime)`

This tells JMH to measure the **average time per benchmark operation**.

Example output:

```text
0.554 ns/op
```

`op` means one benchmark operation, usually one execution of the `@Benchmark` method.

JMH does not time a single call directly. It executes the method many times and estimates the average cost per operation.

### `@OutputTimeUnit(TimeUnit.NANOSECONDS)`

Controls only how timing results are displayed.

Instead of:

```text
0.000000000554 seconds/op
```

JMH reports:

```text
0.554 ns/op
```

It does not change what is benchmarked.

---

## Warm-up

```java
@Warmup(iterations = 10, time = 1)
```

Means:

- 10 warm-up iterations
- each iteration runs for about 1 second
- warm-up results do **not** contribute to the final score

Conceptually:

```text
Warmup iteration 1  → run benchmark repeatedly for ~1 second
Warmup iteration 2  → run benchmark repeatedly for ~1 second
...
Warmup iteration 10 → run benchmark repeatedly for ~1 second
```

The purpose is to let the JVM:

- collect runtime profiles
- compile hot methods
- move code through JIT tiers
- reach something closer to steady-state execution

Conceptual sequence:

```text
             NOT MEASURED
                  │
                  ▼
Warmup ──────────────────────────
  1 2 3 4 5 6 7 8 9 10
                  │
       JVM gets hot / C2 optimizes
                  │
                  ▼
Measurement ─────────────────────
  1 2 3 4 5 6 7 8 9 10
                  │
                  ▼
             final result
```

---

## Measurement iterations

```java
@Measurement(iterations = 10, time = 1)
```

Means:

- collect 10 measurement iterations
- each runs for about 1 second
- these values contribute to the final result

Example:

```text
Iteration 1: 0.669 ns/op
Iteration 2: 0.631 ns/op
...
Iteration 10: 0.620 ns/op
```

JMH combines those observations statistically rather than treating one run as authoritative.

---

## Forks

```java
@Fork(value = 3)
```

Means JMH runs the benchmark in **three separate JVM processes**.

Conceptually:

```text
JVM #1
 ├─ warmup ×10
 └─ measurement ×10

JVM #2
 ├─ warmup ×10
 └─ measurement ×10

JVM #3
 ├─ warmup ×10
 └─ measurement ×10
```

Why this matters:

Different JVM executions may differ slightly in:

- compilation decisions
- GC timing
- CPU scheduling
- memory layout
- runtime profiling history

Fresh JVMs make the result more robust.

With our configuration:

```text
3 forks × 10 measurement iterations = 30 measurements
```

That is why the result table often shows:

```text
Cnt = 30
```

---

## Preview features in forked JVMs

```java
@Fork(
    value = 3,
    jvmArgsAppend = "--enable-preview"
)
```

Every JVM created by JMH receives:

```text
--enable-preview
```

This is required because the Valhalla experiments use JDK 28 preview features such as `value class`.

If JMH itself is also launched with:

```bash
java --enable-preview -jar ...
```

the VM options may show `--enable-preview` twice. That is harmless.

---

## Benchmark state

```java
@State(Scope.Thread)
```

JMH needs to know how benchmark state is shared.

For example:

```java
@State(Scope.Thread)
public class ScalarizationBenchmark {
    private int x = 17;
    private int y = 31;
}
```

`Scope.Thread` means every benchmark worker thread gets its own state instance.

With multiple threads:

```text
Thread 1 → state instance A
Thread 2 → state instance B
Thread 3 → state instance C
```

In our current experiments we use one benchmark thread, so this distinction is not yet important, but `Scope.Thread` is appropriate for isolated per-thread state.

---

# How to read JMH results

A typical result table looks like:

```text
Benchmark                                                Mode  Cnt   Score    Error   Units
ScalarizationBenchmark.identityPoint                     avgt   30   0.609 ±  0.026   ns/op
ScalarizationBenchmark.identityPoint:gc.alloc.rate       avgt   30   0.006 ±  0.001  MB/sec
ScalarizationBenchmark.identityPoint:gc.alloc.rate.norm  avgt   30  ≈ 10⁻⁵             B/op
ScalarizationBenchmark.identityPoint:gc.count            avgt   30     ≈ 0           counts
```

## `Mode`

```text
avgt
```

Means:

```java
Mode.AverageTime
```

The benchmark measures average time per operation.

## `Cnt`

```text
30
```

Number of measurement observations contributing to the reported score.

In this project:

```text
3 forks × 10 measurement iterations = 30
```

## `Score`

Example:

```text
0.609 ns/op
```

Means the benchmark operation took approximately 0.609 nanoseconds on average.

Do not interpret the number as an exact physical constant.

For example:

```text
IdentityPoint   0.609 ns/op
ValuePoint      0.554 ns/op
```

does **not automatically mean** that value classes are meaningfully faster.

At very small timings, optimizer behavior, CPU effects, and benchmark mechanics matter. Always interpret the timing together with the purpose of the experiment.

## `Error`

Example:

```text
0.609 ± 0.026 ns/op
```

The `±` value represents JMH's reported statistical uncertainty around the score.

Think approximately:

```text
IdentityPoint ≈ around 0.61 ns/op
```

rather than treating `0.609` as perfectly exact.

JMH may also print an explicit confidence interval such as:

```text
CI (99.9%): [0.583, 0.635]
```

---

# GC profiler metrics

We run benchmarks with:

```bash
-prof gc
```

This adds allocation and GC information.

For the Valhalla experiments, these metrics are often more informative than raw timing.

## `gc.alloc.rate`

Example:

```text
929.798 MB/sec
```

Means the benchmark is allocating memory at roughly 930 megabytes per second while running.

This measures **allocation traffic over time**.

It can become large even when each object is tiny if the benchmark executes many operations per second.

## `gc.alloc.rate.norm`

This is usually the most useful allocation metric.

Example:

```text
16 B/op
```

Means:

> Each benchmark operation causes approximately 16 bytes of allocation.

This is extremely useful when the benchmark creates one conceptual object per operation.

For example:

```java
new IdentityPoint(x, y)
```

combined with:

```text
16 B/op
```

strongly indicates that the object is actually being materialized.

### Interpreting `≈ 10⁻⁵ B/op`

Example:

```text
≈ 10⁻⁵ B/op
```

Do **not** interpret this literally as an object occupying a tiny fraction of a byte.

For practical purposes this means:

```text
≈ 0 B/op
```

There is no meaningful allocation attributable to each benchmark operation.

The tiny reported value is usually benchmark/JVM background noise divided over a very large number of operations.

## `gc.count`

Example:

```text
602 counts
```

This is the accumulated number of garbage collection events across the measured benchmark run.

It does **not** mean:

```text
602 collections per operation
```

Some profiler results are reported as totals (`Sum`) over all iterations/forks.

If the output says:

```text
gc.count ≈ 0
```

there was essentially no GC pressure attributable to the benchmark.

## `gc.time`

Example:

```text
178 ms
```

This is accumulated time spent performing garbage collection during the measured runs.

It is not:

```text
178 ms/op
```

It is a total over the benchmark execution.

---

# Example: Experiment B

Benchmark:

```java
@Benchmark
public int identityPoint() {
    IdentityPoint point = new IdentityPoint(x, y);
    return point.sum();
}
```

Observed result:

```text
Time        ~0.609 ns/op
Allocation  ~0 B/op
GC          ~0
```

Equivalent value-object benchmark:

```java
@Benchmark
public int valuePoint() {
    ValuePoint point = new ValuePoint(x, y);
    return point.sum();
}
```

Observed result:

```text
Time        ~0.554 ns/op
Allocation  ~0 B/op
GC          ~0
```

Interpretation:

```text
Java source contains:

new IdentityPoint(...)
       │
       ▼
HotSpot Escape Analysis
       │
"Nobody observes this object's identity"
       │
       ▼
Scalar replacement
       │
       ▼
No materialized object allocation
```

The important lesson is:

> `new` in Java source does not necessarily mean that a heap allocation survives at runtime.

HotSpot can eliminate ordinary identity-object allocations when escape analysis proves the object does not need to exist as a separate runtime object.

---

# Example: Experiment B2

Identity-sensitive benchmark:

```java
@Benchmark
public int identityPointWithIdentity() {
    IdentityPoint point = new IdentityPoint(x, y);
    return System.identityHashCode(point) ^ point.sum();
}
```

Observed result:

```text
~16.4 ns/op
16 B/op
~930 MB/sec allocation rate
measurable GC activity
```

Conceptual interpretation:

```text
IdentityPoint
     │
     ▼
System.identityHashCode(point)
     │
     ▼
Identity becomes observable
     │
     ▼
HotSpot must preserve that identity
     │
     ▼
Materialized object
     │
     ▼
16 bytes allocated per operation
```

The value-object comparison remained effectively allocation-free:

```text
~0.55 ns/op
~0 B/op
~0 GC
```

The correct conclusion is **not**:

> Value classes are 30× faster than classes.

The two benchmarks do not have identical semantics.

The useful conclusion is:

> When object identity becomes observable, identity can constrain optimization. A value object has no identity requirement, so the JVM has more freedom to avoid materialization.

---

# Why Experiment B and B2 belong together

Experiment B:

```text
IdentityPoint → ~0 B/op
ValuePoint    → ~0 B/op
```

Conclusion:

> HotSpot is already capable of eliminating ordinary objects when identity does not matter.

Experiment B2:

```text
IdentityPoint with observed identity → 16 B/op
ValuePoint without identity          → ~0 B/op
```

Conclusion:

> Identity itself can constrain optimization.

This is a more accurate Valhalla story than saying:

```text
classes allocate
value classes do not
```

That statement would be false.

---

# Why naive JVM benchmarks are dangerous

A benchmark such as:

```java
long start = System.nanoTime();

for (int i = 0; i < 1_000_000; i++) {
    new ValuePoint(10, 20);
}

long end = System.nanoTime();
```

is not trustworthy.

The compiler may notice that:

```java
new ValuePoint(10, 20)
```

has no observable effect.

It may eliminate the entire operation.

The benchmark could then appear extremely fast even though it is no longer measuring object creation.

JMH does not make bad benchmarks impossible, but it provides infrastructure designed specifically for JVM microbenchmarking and reduces many common sources of error.

---

# Practical reading checklist

When looking at future JMH output, focus first on:

```text
Score
  └── how long does one operation take?

Error
  └── how uncertain or variable is that estimate?

gc.alloc.rate.norm
  └── how many bytes are allocated per operation?

gc.alloc.rate
  └── how much allocation traffic occurs per second?

gc.count
  └── is that allocation creating GC pressure?

gc.time
  └── how much measured time was spent in GC?
```

For the Valhalla experiments, train your eye to look first at:

```text
gc.alloc.rate.norm
```

because one of our central questions is:

> Did the conceptual Java object actually become a materialized allocation at runtime?

---

# Benchmark lifecycle cheat sheet

```text
@Warmup(iterations = 10)
       │
       └── prepare JVM/JIT
           results are NOT included

@Measurement(iterations = 10)
       │
       └── collect 10 measured observations

@Fork(3)
       │
       └── repeat in 3 fresh JVMs

             ↓

     30 measured observations

             ↓

        Score ± Error
```

---

# Important rule for this project

Never interpret a benchmark from one number alone.

Always ask:

1. What semantic behavior does this benchmark require?
2. Did the JIT eliminate or transform the code?
3. Is allocation actually occurring?
4. Is the benchmark comparing equivalent semantics?
5. Is the observed difference large and stable enough to matter?
6. Is the result specific to this JVM/build/hardware combination?

For the Valhalla project, benchmark results should be presented as:

> **Observed on this JDK 28 EA / HotSpot environment**

rather than as universal performance guarantees.
