package com.falderete.valhalla;

import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 10, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(value = 3, jvmArgsAppend = "--enable-preview")
@State(Scope.Thread)
public class ScalarizationBenchmark {

  private int x = 17;
  private int y = 31;

  static final class IdentityPoint {
    final int x;
    final int y;

    IdentityPoint(int x, int y) {
      this.x = x;
      this.y = y;
    }

    int sum() {
      return x + y;
    }
  }

  static value class ValuePoint {
    int x;
    int y;

    ValuePoint(int x, int y) {
      this.x = x;
      this.y = y;
    }

    int sum() {
      return x + y;
    }
  }

  @Benchmark
  public int identityPoint() {
    IdentityPoint point = new IdentityPoint(x, y);
    return point.sum();
  }

  @Benchmark
  public int valuePoint() {
    ValuePoint point = new ValuePoint(x, y);
    return point.sum();
  }

  @Benchmark
  public int identityPointWithIdentity() {
    IdentityPoint point = new IdentityPoint(x, y);
    return System.identityHashCode(point) ^ point.sum();
  }

  @Benchmark
  public int valuePointWithoutIdentity() {
    ValuePoint point = new ValuePoint(x, y);
    return point.sum();
  }
}
