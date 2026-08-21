package com.falderete.valhalla;

import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 3, jvmArgsAppend = "--enable-preview")
public class ArrayStorageBenchmark {

  static final class IdentityRGB {
    final byte r;
    final byte g;
    final byte b;

    IdentityRGB(byte r, byte g, byte b) {
      this.r = r;
      this.g = g;
      this.b = b;
    }

    int sum() {
      return r + g + b;
    }
  }

  static value class ValueRGB {
    byte r;
    byte g;
    byte b;

    ValueRGB(byte r, byte g, byte b) {
      this.r = r;
      this.g = g;
      this.b = b;
    }

    int sum() {
      return r + g + b;
    }
  }

  @State(Scope.Thread)
  public static class BenchmarkState {

    @Param({"1000", "10000"})
    int size;

    IdentityRGB[] identityArray;
    ValueRGB[] valueArray;

    @Setup(Level.Trial)
    public void setup() {
      identityArray = new IdentityRGB[size];
      valueArray = new ValueRGB[size];

      for (int i = 0; i < size; i++) {
        byte r = (byte) i;
        byte g = (byte) (i + 1);
        byte b = (byte) (i + 2);

        identityArray[i] = new IdentityRGB(r, g, b);
        valueArray[i] = new ValueRGB(r, g, b);
      }
    }
  }

  // ---------------------------------------------------------
  // C1 — Allocation / storage
  // ---------------------------------------------------------

  @Benchmark
  public IdentityRGB[] createIdentityArray(BenchmarkState state) {
    IdentityRGB[] array = new IdentityRGB[state.size];

    for (int i = 0; i < state.size; i++) {
      array[i] = new IdentityRGB(
          (byte) i,
          (byte) (i + 1),
          (byte) (i + 2)
      );
    }

    return array;
  }

  @Benchmark
  public ValueRGB[] createValueArray(BenchmarkState state) {
    ValueRGB[] array = new ValueRGB[state.size];

    for (int i = 0; i < state.size; i++) {
      array[i] = new ValueRGB(
          (byte) i,
          (byte) (i + 1),
          (byte) (i + 2)
      );
    }

    return array;
  }

  // ---------------------------------------------------------
  // C2 — Traversal
  // ---------------------------------------------------------

  @Benchmark
  public long traverseIdentityArray(BenchmarkState state) {
    long total = 0;

    for (IdentityRGB rgb : state.identityArray) {
      total += rgb.sum();
    }

    return total;
  }

  @Benchmark
  public long traverseValueArray(BenchmarkState state) {
    long total = 0;

    for (ValueRGB rgb : state.valueArray) {
      total += rgb.sum();
    }

    return total;
  }
}
