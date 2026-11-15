package com.aedro;

import java.awt.Color;

/** Una pegatina: posición del cubito, dirección de su cara (normal) y color. */
public record Pegatina(int x, int y, int z, int nx, int ny, int nz, Color color) {

    /** Valor de la posición en el eje dado (0 = X, 1 = Y, 2 = Z). */
    public int coordenada(int eje) {
        return switch (eje) {
            case 0 -> x;
            case 1 -> y;
            default -> z;
        };
    }

    /** Devuelve la pegatina girada 90° alrededor del eje (matemática entera, sin errores). */
    public Pegatina girar(int eje) {
        return switch (eje) {
            case 0 -> new Pegatina(x, -z, y, nx, -nz, ny, color);
            case 1 -> new Pegatina(z, y, -x, nz, ny, -nx, color);
            default -> new Pegatina(-y, x, z, -ny, nx, nz, color);
        };
    }

    /** Las 4 esquinas del cuadrado de esta pegatina; 'mitad' es medio lado. */
    public Punto3D[] esquinas(double mitad) {
        int eje = nx != 0 ? 0 : ny != 0 ? 1 : 2;
        double[] centro = {x + nx * 0.5, y + ny * 0.5, z + nz * 0.5};
        int a = (eje + 1) % 3, b = (eje + 2) % 3;
        double[][] signos = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        Punto3D[] resultado = new Punto3D[4];
        for (int i = 0; i < 4; i++) {
            double[] p = centro.clone();
            p[a] += signos[i][0] * mitad;
            p[b] += signos[i][1] * mitad;
            resultado[i] = new Punto3D(p[0], p[1], p[2]);
        }
        return resultado;
    }
}