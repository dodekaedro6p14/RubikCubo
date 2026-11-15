package com.aedro;

/** Punto inmutable en 3D. Cada rotación devuelve un punto nuevo. */
public record Punto3D(double x, double y, double z) {

    public Punto3D rotarX(double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new Punto3D(x, y * c - z * s, y * s + z * c);
    }

    public Punto3D rotarY(double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new Punto3D(x * c + z * s, y, -x * s + z * c);
    }

    public Punto3D rotarZ(double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new Punto3D(x * c - y * s, x * s + y * c, z);
    }
}