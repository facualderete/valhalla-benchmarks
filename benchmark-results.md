# Project Valhalla Benchmark Results

This document consolidates the benchmark experiments performed for the Valhalla webinar project.

The goal is not to prove that value classes are universally faster. The goal is to observe how **identity semantics, scalarization, storage representation, and generic/polymorphic boundaries** affect allocation and runtime behavior on the tested JDK 28 EA / HotSpot environment.

## Test environment

```text
JDK: OpenJDK 28-ea
VM: OpenJDK 64-Bit Server VM / HotSpot
Build: 28-ea+10-569
JMH: 1.37
Preview features enabled
```

GC allocation profiling was collected with `-prof gc`. For these experiments, the most useful metric is `gc.alloc.rate.norm`, which reports approximately how many bytes are allocated per benchmark operation.

---

# Experiment A — Value-object semantics

Purpose: confirm that the JDK 28 EA build supports value-object semantics.

Observed behavior:

```text
IdentityPoint:
i1 == i2: false
has identity: true

ValuePoint:
v1 == v2: true
has identity: false
```

Main takeaway:

> Removing identity requirements gives the JVM more freedom in how values are represented.

---

# Experiment B — Scalarization of non-escaping objects

Purpose: compare a normal identity class and a value class when both are local, non-escaping objects.

Observed results:

```text
IdentityPoint:
  ~0.609 ns/op
  ~0 B/op
  ~0 GC

ValuePoint:
  ~0.554 ns/op
  ~0 B/op
  ~0 GC
```

Interpretation:

```text
new IdentityPoint(...)
        │
        ▼
Escape analysis
        │
        ▼
object does not escape
        │
        ▼
Scalar replacement
        │
        ▼
No materialized allocation
```

Main takeaway:

> Value classes do not automatically outperform ordinary classes in trivial local code. HotSpot can already eliminate ordinary objects when their identity is not observable.

---

# Experiment B2 — Observable identity forces materialization

Identity-sensitive benchmark:

```java
@Benchmark
public int identityPointWithIdentity() {
    IdentityPoint point = new IdentityPoint(x, y);
    return System.identityHashCode(point) ^ point.sum();
}
```

Observed results:

```text
IdentityPoint with observable identity:
  ~16.409 ns/op
  16 B/op
  ~929.8 MB/sec allocation rate
  substantial GC activity

ValuePoint without identity:
  ~0.554 ns/op
  ~0 B/op
  ~0 GC
```

Interpretation:

```text
IdentityPoint
     │
     ▼
System.identityHashCode(...)
     │
     ▼
identity must be preserved
     │
     ▼
object must materialize
     │
     ▼
16 bytes allocated per operation
```

Main takeaway:

> Identity itself can constrain optimization.

Experiment B and B2 should be presented together:

```text
B:
Identity not observed
→ both objects disappear

B2:
Identity explicitly observed
→ identity object materializes
```

---

# Experiment C1 — Concrete array storage

Purpose: measure persistent storage rather than temporary local objects.

Value type:

```java
static value class ValueRGB {
    byte r;
    byte g;
    byte b;
}
```

## Results

### 1,000 elements

```text
IdentityRGB[]
  creation: ~1.830 µs/op
  allocation: ~20,016 B/op

ValueRGB[]
  creation: ~0.702 µs/op
  allocation: ~4,016 B/op
```

### 10,000 elements

```text
IdentityRGB[]
  creation: ~18.043 µs/op
  allocation: ~200,016 B/op

ValueRGB[]
  creation: ~6.868 µs/op
  allocation: ~40,016 B/op
```

Effective storage cost:

```text
IdentityRGB[] → ~20 bytes/value
ValueRGB[]    → ~4 bytes/value
```

The result is consistent with roughly four bytes of array stride per `ValueRGB` on this build.

Main takeaway:

> On this JDK 28 EA / HotSpot build, `ValueRGB[]` showed about a 5× reduction in effective storage cost compared with the equivalent identity-object array.

This should not be generalized into “every value-class array is always flattened.”

---

# Experiment C2 — Array traversal

Purpose: determine whether the denser value-array representation also improves traversal speed.

### 1,000 elements

```text
IdentityRGB[] → ~0.471 µs/op
ValueRGB[]    → ~0.807 µs/op
```

### 10,000 elements

```text
IdentityRGB[] → ~7.853 µs/op
ValueRGB[]    → ~8.084 µs/op
```

Allocation during traversal was effectively zero for both.

Main takeaway:

> Representation efficiency can be real even when traversal speed does not improve.

```text
memory density
≠
guaranteed CPU throughput improvement
```

---

# Experiment D1 — Concrete value array vs `Object[]`

Purpose: observe what happens when the same value type crosses a polymorphic `Object` boundary.

## Results for 10,000 elements

```text
ValueRGB[]
  creation: ~6.823 µs/op
  allocation: ~40,016 B/op

Object[]
  creation: ~18.137 µs/op
  allocation: ~200,016 B/op
```

Effective storage:

```text
ValueRGB[] → ~4 bytes/value
Object[]   → ~20 bytes/value
```

Main takeaway:

> Crossing into polymorphic reference-shaped storage can remove the density advantage of the value class.

---

# Experiment D2 — Generic `List<ValueRGB>`

Purpose: observe whether today's generic collection representation preserves the same density advantage as a concrete value array.

### 1,000 elements

```text
List<ValueRGB>
  creation: ~2.697 µs/op
  allocation: ~20,040 B/op
```

### 10,000 elements

```text
List<ValueRGB>
  creation: ~24.748 µs/op
  allocation: ~200,040 B/op
```

Main takeaway:

> A value class can be used in generic APIs, but today's generic representation does not automatically become a specialized flattened container.

---

# Experiment D traversal — concrete vs polymorphic vs generic

### 1,000 elements

```text
ValueRGB[]       ~0.802 µs/op
Object[]         ~0.726 µs/op
List<ValueRGB>   ~0.786 µs/op
```

### 10,000 elements

```text
ValueRGB[]       ~8.073 µs/op
Object[]         ~7.360 µs/op
List<ValueRGB>   ~8.130 µs/op
```

Allocation during traversal remained effectively zero for all three.

Main takeaway:

> The representation advantage of value classes is workload-dependent. Memory efficiency and CPU speed are related but separate concerns.

---

# Consolidated findings

```text
B  — Ordinary non-escaping objects can already disappear.
B2 — Observable identity can force materialization.
C  — Concrete value arrays can be dramatically denser.
D  — Object/generic boundaries can lose that density advantage.
```

The overall story is:

```text
identity
   ↓
semantic constraints
   ↓
representation freedom
   ↓
optimization opportunities
```

---

# What the experiments do NOT prove

These benchmarks do not justify statements such as:

```text
Value classes are always faster.
Value objects never allocate.
Value objects live on the stack.
All value arrays are flattened.
Generic collections already specialize value types.
Flattened storage always improves traversal speed.
Valhalla eliminates GC.
```

---

# Webinar-safe conclusions

> Value objects remove identity requirements, which gives the JVM additional representation and optimization freedom.

> HotSpot can already scalar-replace ordinary identity objects when identity is not observable.

> When identity must be preserved, it can prevent allocation elimination.

> On the tested JDK 28 EA build, a small concrete value array showed dramatically denser storage than the equivalent identity-object array.

> That storage advantage disappeared when the same values were stored through `Object[]` or `List<ValueRGB>`.

> Denser storage did not automatically produce faster traversal in the tested workloads.

> Valhalla performance benefits should be discussed as workload- and representation-dependent, not as universal guarantees.

---

# Presentation narrative

```text
1. Semantics
   "What changes when an object has no identity?"

2. B
   "Does value class automatically mean no allocation?"
   → No. HotSpot can already eliminate ordinary objects.

3. B2
   "What happens when identity actually matters?"
   → The identity object must materialize.

4. C
   "What if the values must genuinely be stored?"
   → Concrete value arrays can become dramatically denser.

5. D
   "What if we cross into Object or generics?"
   → Some representation advantages can disappear.

6. Final message
   "Valhalla is about representation freedom, not magical performance."
```

---

# Raw result artifacts

Keep the raw outputs together with this document. They remain the source of truth; this file is the interpretation layer for the webinar draft and future presentation.

```text
results/value-object-semantics.txt
results/scalarization.txt
results/scalarization.json
results/scalarization-compilation.txt
results/identity-cost.txt
results/identity-cost.json
results/array-storage.txt
results/array-storage.json
results/array-traversal.txt
results/array-traversal.json
results/generic-boundary-storage.txt
results/generic-boundary-storage.json
results/generic-boundary-traversal.txt
results/generic-boundary-traversal.json
```
