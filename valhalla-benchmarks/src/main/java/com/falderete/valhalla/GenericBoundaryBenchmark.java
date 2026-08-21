package com.falderete.valhalla;

import org.openjdk.jmh.annotations.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 3, jvmArgsAppend = "--enable-preview")
public class GenericBoundaryBenchmark {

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

    ValueRGB[] concreteArray;
    Object[] objectArray;
    List<ValueRGB> valueList;

    @Setup(Level.Trial)
    public void setup() {
      concreteArray = new ValueRGB[size];
      objectArray = new Object[size];
      valueList = new ArrayList<>(size);

      for (int i = 0; i < size; i++) {
        ValueRGB value = new ValueRGB(
            (byte) i,
            (byte) (i + 1),
            (byte) (i + 2)
        );

        concreteArray[i] = value;
        objectArray[i] = value;
        valueList.add(value);
      }
    }
  }

  // ---------------------------------------------------------
  // D1 — Polymorphic Object[] boundary
  // ---------------------------------------------------------

  @Benchmark
  public long traverseConcreteArray(BenchmarkState state) {
    long total = 0;

    for (ValueRGB value : state.concreteArray) {
      total += value.sum();
    }

    return total;
  }

  @Benchmark
  public long traverseObjectArray(BenchmarkState state) {
    long total = 0;

    for (Object object : state.objectArray) {
      ValueRGB value = (ValueRGB) object;
      total += value.sum();
    }

    return total;
  }

  // ---------------------------------------------------------
  // D2 — Generic List<T> boundary
  // ---------------------------------------------------------

  @Benchmark
  public long traverseValueList(BenchmarkState state) {
    long total = 0;

    for (ValueRGB value : state.valueList) {
      total += value.sum();
    }

    return total;
  }

  @Benchmark
  public ValueRGB[] createConcreteArray(BenchmarkState state) {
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

  @Benchmark
  public Object[] createObjectArray(BenchmarkState state) {
    Object[] array = new Object[state.size];

    for (int i = 0; i < state.size; i++) {
      array[i] = new ValueRGB(
          (byte) i,
          (byte) (i + 1),
          (byte) (i + 2)
      );
    }

    return array;
  }

  @Benchmark
  public List<ValueRGB> createValueList(BenchmarkState state) {
    List<ValueRGB> list = new ArrayList<>(state.size);

    for (int i = 0; i < state.size; i++) {
      list.add(new ValueRGB(
          (byte) i,
          (byte) (i + 1),
          (byte) (i + 2)
      ));
    }

    return list;
  }
}
