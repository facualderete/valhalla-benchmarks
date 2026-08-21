package com.falderete.valhalla;

import java.util.Objects;

public class ValueObjectDemo {

  static class IdentityPoint {
    final int x;
    final int y;

    IdentityPoint(int x, int y) {
      this.x = x;
      this.y = y;
    }
  }

  static value class ValuePoint {
    int x;
    int y;

    ValuePoint(int x, int y) {
      this.x = x;
      this.y = y;
    }
  }

  public static void main(String[] args) {
    var i1 = new IdentityPoint(10, 20);
    var i2 = new IdentityPoint(10, 20);

    var v1 = new ValuePoint(10, 20);
    var v2 = new ValuePoint(10, 20);

    System.out.println("IdentityPoint:");
    System.out.println("i1 == i2: " + (i1 == i2));
    System.out.println("has identity: " + Objects.hasIdentity(i1));

    System.out.println();

    System.out.println("ValuePoint:");
    System.out.println("v1 == v2: " + (v1 == v2));
    System.out.println("has identity: " + Objects.hasIdentity(v1));
  }
}
