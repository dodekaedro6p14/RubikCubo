package com.aedro;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.Random;

public class PanelCubo extends JPanel {

    /** Un giro: nombre en notación estándar, eje, capa y sentido (horario visto desde fuera). */
    private record Movimiento(String nombre, int eje, int capa, int sentido) {
        Movimiento inverso() {
            return new Movimiento(nombre + "'", eje, capa, -sentido);
        }
    }

    private record CaraVisible(Path2D.Double base, Path2D.Double pegatina, Color color, double z) { }

    // Las 6 primeras son caras; las 3 últimas, capas centrales
    private static final Movimiento[] MOVIMIENTOS = {
            new Movimiento("U", 1, 1, 1),
            new Movimiento("D", 1, -1, -1),
            new Movimiento("L", 0, -1, -1),
            new Movimiento("R", 0, 1, 1),
            new Movimiento("F", 2, -1, -1),
            new Movimiento("B", 2, 1, 1),
            new Movimiento("M", 0, 0, -1),
            new Movimiento("E", 1, 0, -1),
            new Movimiento("S", 2, 0, -1)
    };

    private static final String[] MENU = {
            "MENÚ DE TECLADO",
            "",
            "Caras (Shift = sentido contrario)",
            "  U arriba      D abajo",
            "  L izquierda   R derecha",
            "  F frente      B atrás",
            "Capas centrales",
            "  M lateral     E horizontal",
            "  S frontal",
            "Vista",
            "  Flechas o ratón: girar el cubo",
            "Otros",
            "  Espacio: mezclar",
            "  Esc: reiniciar todo",
            "  H: mostrar/ocultar menú"
    };

    private static final double DISTANCIA_CAMARA = 9;
    private static final double VELOCIDAD = 0.18;      // radianes por fotograma
    private static final double PASO_VISTA = 0.15;
    private static final double VISTA_INICIAL_X = -0.5;
    private static final double VISTA_INICIAL_Y = 0.6;

    private final CuboRubik cubo = new CuboRubik();
    private final Queue<Movimiento> cola = new ArrayDeque<>();
    private final Random azar = new Random();
    private final BufferedImage fondo = cargarFondo();

    private double vistaX = VISTA_INICIAL_X;
    private double vistaY = VISTA_INICIAL_Y;
    private Movimiento actual;
    private double angulo;
    private String ultimo = "-";
    private boolean menuVisible = true;
    private Point ultimoClic;

    public PanelCubo() {
        setBackground(new Color(30, 30, 36));

        // Animación: ~60 fotogramas por segundo
        new Timer(16, e -> {
            avanzar();
            repaint();
        }).start();

        // Arrastra con el ratón para girar la vista
        MouseAdapter raton = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { ultimoClic = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                vistaX += (e.getY() - ultimoClic.y) * 0.01;
                vistaY += (e.getX() - ultimoClic.x) * 0.01;
                ultimoClic = e.getPoint();
            }
        };
        addMouseListener(raton);
        addMouseMotionListener(raton);
        configurarTeclado();
    }

    private static BufferedImage cargarFondo() {
        try {
            URL url = PanelCubo.class.getResource("/fondo.jpg");
            return url == null ? null : ImageIO.read(url);
        } catch (IOException e) {
            return null;
        }
    }

    // ---------- Teclado ----------

    private void configurarTeclado() {
        for (Movimiento m : MOVIMIENTOS) {
            asignarTecla(m.nombre(), () -> cola.add(m));
            asignarTecla("shift " + m.nombre(), () -> cola.add(m.inverso()));
        }
        asignarTecla("UP", () -> vistaX += PASO_VISTA);
        asignarTecla("DOWN", () -> vistaX -= PASO_VISTA);
        asignarTecla("LEFT", () -> vistaY += PASO_VISTA);
        asignarTecla("RIGHT", () -> vistaY -= PASO_VISTA);
        asignarTecla("SPACE", this::mezclar);
        asignarTecla("ESCAPE", this::reiniciar);
        asignarTecla("H", () -> menuVisible = !menuVisible);
    }

    private void asignarTecla(String tecla, Runnable accion) {
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(tecla), tecla);
        getActionMap().put(tecla, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                accion.run();
                repaint();
            }
        });
    }

    private void mezclar() {
        for (int i = 0; i < 20; i++) {
            Movimiento m = MOVIMIENTOS[azar.nextInt(6)]; // solo caras
            cola.add(azar.nextBoolean() ? m : m.inverso());
        }
    }

    private void reiniciar() {
        cola.clear();
        actual = null;
        angulo = 0;
        cubo.reiniciar();
        vistaX = VISTA_INICIAL_X;
        vistaY = VISTA_INICIAL_Y;
        ultimo = "-";
    }

    // ---------- Animación de giros ----------

    private void avanzar() {
        if (actual == null) {
            actual = cola.poll();
            angulo = 0;
            if (actual != null) ultimo = actual.nombre();
        }
        if (actual == null) return;

        double paso = cola.size() > 2 ? VELOCIDAD * 2.5 : VELOCIDAD; // más rápido si hay cola larga
        angulo += actual.sentido() * paso;
        if (Math.abs(angulo) >= Math.PI / 2) {
            cubo.girarCapa(actual.eje(), actual.capa(), actual.sentido());
            actual = null;
            angulo = 0;
        }
    }

    // ---------- Dibujo ----------

    private Punto3D girarEje(Punto3D p, int eje, double a) {
        return switch (eje) {
            case 0 -> p.rotarX(a);
            case 1 -> p.rotarY(a);
            default -> p.rotarZ(a);
        };
    }

    /** Aplica el giro de la capa en animación (si corresponde) y luego la vista. */
    private Punto3D transformar(Punto3D p, boolean animada) {
        if (animada) p = girarEje(p, actual.eje(), angulo);
        return p.rotarX(vistaX).rotarY(vistaY);
    }

    /** Perspectiva: lo lejano se ve más pequeño. */
    private Point2D.Double proyectar(Punto3D p) {
        double factor = DISTANCIA_CAMARA / (DISTANCIA_CAMARA + p.z());
        double escala = Math.min(getWidth(), getHeight()) / 6.5;
        return new Point2D.Double(
                getWidth() / 2.0 + p.x() * factor * escala,
                getHeight() / 2.0 - p.y() * factor * escala);
    }

    private Path2D.Double contorno(Punto3D[] esquinas, boolean animada) {
        Path2D.Double forma = new Path2D.Double();
        for (int k = 0; k < esquinas.length; k++) {
            Point2D.Double pt = proyectar(transformar(esquinas[k], animada));
            if (k == 0) forma.moveTo(pt.x, pt.y); else forma.lineTo(pt.x, pt.y);
        }
        forma.closePath();
        return forma;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        dibujarFondo(g2);
        dibujarCubo(g2);
        dibujarTextos(g2);
    }

    private void dibujarFondo(Graphics2D g2) {
        if (fondo == null) return;
        g2.drawImage(fondo, 0, 0, getWidth(), getHeight(), null);
        g2.setColor(new Color(0, 0, 0, 120)); // velo oscuro para que se lea el texto
        g2.fillRect(0, 0, getWidth(), getHeight());
    }

    private void dibujarCubo(Graphics2D g2) {
        List<CaraVisible> visibles = new ArrayList<>();
        for (Pegatina p : cubo.pegatinas()) {
            boolean animada = actual != null && p.coordenada(actual.eje()) == actual.capa();

            // Si la cara mira hacia atrás, no se ve
            Punto3D normal = transformar(new Punto3D(p.nx(), p.ny(), p.nz()), animada);
            if (normal.z() >= 0) continue;

            Punto3D centro = transformar(
                    new Punto3D(p.x() + p.nx() * 0.5, p.y() + p.ny() * 0.5, p.z() + p.nz() * 0.5), animada);
            visibles.add(new CaraVisible(
                    contorno(p.esquinas(0.5), animada),   // fondo negro del cubito
                    contorno(p.esquinas(0.44), animada),  // pegatina de color
                    p.color(),
                    centro.z()));
        }

        // De lo más lejano a lo más cercano
        visibles.sort(Comparator.comparingDouble(CaraVisible::z).reversed());
        for (CaraVisible c : visibles) {
            g2.setColor(new Color(20, 20, 20));
            g2.fill(c.base());
            g2.setColor(c.color());
            g2.fill(c.pegatina());
        }
    }

    private void dibujarTextos(Graphics2D g2) {
        g2.setColor(Color.WHITE);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 30));
        String titulo = "CUBO RUBIK";
        g2.drawString(titulo, (getWidth() - g2.getFontMetrics().stringWidth(titulo)) / 2, 45);

        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        String estado = "Último movimiento: " + ultimo + (cola.isEmpty() ? "" : "   (en cola: " + cola.size() + ")");
        g2.drawString(estado, (getWidth() - g2.getFontMetrics().stringWidth(estado)) / 2, 70);

        if (menuVisible) dibujarMenu(g2);
    }

    private void dibujarMenu(Graphics2D g2) {
        g2.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        FontMetrics fm = g2.getFontMetrics();
        int ancho = 0;
        for (String linea : MENU) ancho = Math.max(ancho, fm.stringWidth(linea));
        ancho += 24;
        int alto = MENU.length * fm.getHeight() + 20;
        int y0 = getHeight() - alto - 12;

        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRoundRect(12, y0, ancho, alto, 16, 16);
        g2.setColor(Color.WHITE);
        int y = y0 + 10 + fm.getAscent();
        for (String linea : MENU) {
            g2.drawString(linea, 24, y);
            y += fm.getHeight();
        }
    }
}