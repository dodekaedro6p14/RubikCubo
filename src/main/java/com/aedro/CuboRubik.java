package com.aedro;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CuboRubik {

    private static final Color BLANCO = new Color(245, 245, 245);
    private static final Color AMARILLO = new Color(241, 196, 15);
    private static final Color VERDE = new Color(46, 204, 113);
    private static final Color AZUL = new Color(52, 152, 219);
    private static final Color ROJO = new Color(231, 76, 60);
    private static final Color NARANJA = new Color(230, 126, 34);

    private List<Pegatina> pegatinas;

    public CuboRubik() {
        reiniciar();
    }

    /** Deja el cubo resuelto. */
    public void reiniciar() {
        pegatinas = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x == 1) pegatinas.add(new Pegatina(x, y, z, 1, 0, 0, ROJO));
                    if (x == -1) pegatinas.add(new Pegatina(x, y, z, -1, 0, 0, NARANJA));
                    if (y == 1) pegatinas.add(new Pegatina(x, y, z, 0, 1, 0, BLANCO));
                    if (y == -1) pegatinas.add(new Pegatina(x, y, z, 0, -1, 0, AMARILLO));
                    if (z == 1) pegatinas.add(new Pegatina(x, y, z, 0, 0, 1, AZUL));
                    if (z == -1) pegatinas.add(new Pegatina(x, y, z, 0, 0, -1, VERDE));
                }
            }
        }
    }

    /** Gira una capa 90°: eje 0/1/2 = X/Y/Z, capa -1/0/1, sentido +1 o -1. */
    public void girarCapa(int eje, int capa, int sentido) {
        int veces = sentido > 0 ? 1 : 3;
        for (int i = 0; i < pegatinas.size(); i++) {
            Pegatina p = pegatinas.get(i);
            if (p.coordenada(eje) == capa) {
                for (int k = 0; k < veces; k++) p = p.girar(eje);
                pegatinas.set(i, p);
            }
        }
    }

    public List<Pegatina> pegatinas() {
        return Collections.unmodifiableList(pegatinas);
    }
}
