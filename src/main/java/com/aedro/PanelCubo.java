package com.aedro;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.geom.Ellipse2D;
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
import java.nio.file.Files;
import java.nio.file.Path;

public class PanelCubo extends JPanel {

    /** Una letra del teclado: dirección de pantalla que controla, tipo de capa y color. */
    private record Tecla(String letra, String descripcion, Punto3D dir, boolean central, Color color) { }

    /** Giro de capa ya resuelto sobre los ejes reales del cubo. */
    private record Movimiento(Tecla tecla, String nombre, int eje, int capa, int sentido) { }

    /** Orden pendiente: giro de capa (tecla != null) o giro de vista (tecla == null). */
    private record Orden(Tecla tecla, boolean inverso, int ejeVista, int sentidoVista) {
        static Orden capa(Tecla tecla, boolean inverso) {
            return new Orden(tecla, inverso, 0, 0);
        }

        static Orden vista(int eje, int sentido) {
            return new Orden(null, false, eje, sentido);
        }
    }

    private record CaraVisible(Path2D.Double base, Path2D.Double pegatina, Color color, double z,
                               Color relleno, Color borde, Point2D.Double[] flecha,
                               Tecla etiqueta, Point2D.Double centro) { }

    // Las 6 primeras son caras; las 3 últimas, capas centrales
    private static final Tecla[] TECLAS = {
            new Tecla("F", "Cara frontal", new Punto3D(0, 0, -1), false, new Color(30, 144, 255)),
            new Tecla("B", "Cara trasera", new Punto3D(0, 0, 1), false, new Color(170, 90, 255)),
            new Tecla("U", "Cara superior", new Punto3D(0, 1, 0), false, new Color(60, 220, 120)),
            new Tecla("D", "Cara inferior", new Punto3D(0, -1, 0), false, new Color(255, 140, 0)),
            new Tecla("L", "Cara izquierda", new Punto3D(-1, 0, 0), false, new Color(255, 215, 0)),
            new Tecla("R", "Cara derecha", new Punto3D(1, 0, 0), false, new Color(255, 70, 100)),
            new Tecla("M", "Centro lateral", new Punto3D(-1, 0, 0), true, new Color(0, 220, 220)),
            new Tecla("E", "Centro horizontal", new Punto3D(0, -1, 0), true, new Color(255, 105, 180)),
            new Tecla("S", "Centro frontal", new Punto3D(0, 0, -1), true, new Color(190, 255, 60))
    };
    private static final int NUM_CARAS = 6;

    private static final String[] INFO = {
            "Shift + letra: sentido contrario",
            "Flechas: girar el cubo (90 grados)",
            "Espacio: mezclar",
            "Esc: reiniciar",
            "G: guardar partida",
            "C: cargar partida",
            "H: ocultar menu"
    };

    private static final double DISTANCIA_CAMARA = 9;
    private static final double VELOCIDAD = 0.18;      // radianes por fotograma
    private static final double INCLINACION_X = -0.5;  // inclinación fija para ver 3 caras
    private static final double INCLINACION_Y = 0.6;
    private static final double TAM_CUBO = 8;
    private static final int FRAMES_RESALTE = 30;
    private static final int MENU_ANCHO = 300;

    private static Path ARCHIVO = Path.of(System.getProperty("user.home"), "cubo-rubik.txt");
    private final CuboRubik cubo = new CuboRubik();
    private final Queue<Orden> cola = new ArrayDeque<>();
    private final Random azar = new Random();
    private final BufferedImage fondo = cargarFondo();
    private final Punto3D[] orientacion = new Punto3D[3]; // hacia dónde cae cada eje del cubo

    private Movimiento actual;
    private double angulo;
    private Orden vistaActual;
    private double anguloVista;
    private Movimiento resaltado;
    private int brillo;
    private String ultimo = "-";
    private boolean menuVisible = true;
    private BufferedImage fondoEscalado;
    private String aviso= "";
    private int avisoFrames;


    public PanelCubo() {
        setBackground(new Color(30, 30, 36));
        reiniciarOrientacion();

        // Animación: ~60 fotogramas por segundo
        new Timer(16, e -> {
            avanzar();
            repaint();
        }).start();

        configurarTeclado();
        asignarTecla("G", this::guardar);
        asignarTecla("C", this::cargar);
    }

    private static BufferedImage cargarFondo() {
        try {
            URL url = PanelCubo.class.getResource("/fondo.jpg");
            return url == null ? null : ImageIO.read(url);
        } catch (IOException e) {
            return null;
        }
    }

    private void reiniciarOrientacion() {
        orientacion[0] = new Punto3D(1, 0, 0);
        orientacion[1] = new Punto3D(0, 1, 0);
        orientacion[2] = new Punto3D(0, 0, 1);
    }

    // ---------- Teclado ----------

    private void configurarTeclado() {
        for (Tecla t : TECLAS) {
            asignarTecla(t.letra(), () -> cola.add(Orden.capa(t, false)));
            asignarTecla("shift " + t.letra(), () -> cola.add(Orden.capa(t, true)));
        }
        asignarTecla("UP", () -> cola.add(Orden.vista(0, 1)));
        asignarTecla("DOWN", () -> cola.add(Orden.vista(0, -1)));
        asignarTecla("LEFT", () -> cola.add(Orden.vista(1, 1)));
        asignarTecla("RIGHT", () -> cola.add(Orden.vista(1, -1)));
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
            cola.add(Orden.capa(TECLAS[azar.nextInt(NUM_CARAS)], azar.nextBoolean())); // solo caras
        }
    }

    private void mostrarAviso(String texto) {
        aviso = texto;
        avisoFrames = 180; // ~3 segundos
    }

    private void detenerAnimaciones() {
        cola.clear();
        actual = null;
        vistaActual = null;
        resaltado = null;
        angulo = 0;
        anguloVista = 0;
        brillo = 0;
    }

    private void guardar() {
        List<String> lineas = new ArrayList<>();
        StringBuilder o = new StringBuilder();
        for (Punto3D p : orientacion) {
            o.append((int) p.x()).append(' ').append((int) p.y()).append(' ').append((int) p.z()).append(' ');
        }
        lineas.add(o.toString().trim());   // primera línea: orientación de la vista
        lineas.addAll(cubo.exportar());    // siguientes: las 54 pegatinas
        try {
            Files.write(ARCHIVO, lineas);
            mostrarAviso("Partida guardada");
        } catch (IOException e) {
            mostrarAviso("No se pudo guardar");
        }
    }

    private void cargar() {
        if (!Files.exists(ARCHIVO)) {
            mostrarAviso("No hay partida guardada");
            return;
        }
        try {
            List<String> lineas = Files.readAllLines(ARCHIVO);
            String[] t = lineas.get(0).trim().split(" ");
            Punto3D[] nueva = new Punto3D[3];
            for (int i = 0; i < 3; i++) {
                nueva[i] = new Punto3D(Integer.parseInt(t[i * 3]),
                        Integer.parseInt(t[i * 3 + 1]), Integer.parseInt(t[i * 3 + 2]));
            }
            cubo.importar(lineas.subList(1, lineas.size()));
            detenerAnimaciones();
            System.arraycopy(nueva, 0, orientacion, 0, 3);
            mostrarAviso("Partida cargada");
        } catch (IOException | RuntimeException e) {
            mostrarAviso("Archivo no válido");
        }
    }

    private void reiniciar() {
        detenerAnimaciones();
        cubo.reiniciar();
        reiniciarOrientacion();
        ultimo = "-";
    }

    // ---------- Órdenes y animación ----------

    /** Convierte la letra (relativa a la pantalla) en un giro sobre los ejes reales del cubo. */
    private Movimiento resolver(Orden o) {
        Tecla t = o.tecla();
        int eje = 0;
        double mejor = 0;
        for (int i = 0; i < 3; i++) {
            double d = producto(t.dir(), orientacion[i]);
            if (Math.abs(d) > Math.abs(mejor)) {
                mejor = d;
                eje = i;
            }
        }
        int signo = mejor > 0 ? 1 : -1;
        int capa = t.central() ? 0 : signo;
        int sentido = o.inverso() ? -signo : signo;
        return new Movimiento(t, t.letra() + (o.inverso() ? "'" : ""), eje, capa, sentido);
    }

    private void iniciarSiguiente() {
        Orden o = cola.poll();
        if (o == null) return;
        if (o.tecla() == null) {
            vistaActual = o;
            anguloVista = 0;
            ultimo = "Vista " + (o.ejeVista() == 0
                    ? (o.sentidoVista() > 0 ? "↑" : "↓")
                    : (o.sentidoVista() > 0 ? "←" : "→"));
        } else {
            actual = resolver(o);
            angulo = 0;
            ultimo = actual.nombre();
        }
    }

    private void avanzar() {
        if (avisoFrames > 0) avisoFrames--;
        if (actual == null && brillo > 0) brillo--;
        if (actual == null && vistaActual == null) iniciarSiguiente();
        if (actual == null && vistaActual == null) return;

        double paso = cola.size() > 2 ? VELOCIDAD * 2.5 : VELOCIDAD; // más rápido si hay cola larga
        if (actual != null) {
            angulo += actual.sentido() * paso;
            if (Math.abs(angulo) >= Math.PI / 2) {
                cubo.girarCapa(actual.eje(), actual.capa(), actual.sentido());
                resaltado = actual;
                brillo = FRAMES_RESALTE;
                actual = null;
                angulo = 0;
            }
        } else {
            anguloVista += vistaActual.sentidoVista() * paso;
            if (Math.abs(anguloVista) >= Math.PI / 2) {
                aplicarGiroVista(vistaActual);
                vistaActual = null;
                anguloVista = 0;
            }
        }
    }

    /** Fija el giro de vista de 90° en la orientación acumulada (con enteros exactos). */
    private void aplicarGiroVista(Orden o) {
        double a = o.sentidoVista() * Math.PI / 2;
        for (int i = 0; i < 3; i++) {
            Punto3D r = girarEje(orientacion[i], o.ejeVista(), a);
            orientacion[i] = new Punto3D(Math.rint(r.x()), Math.rint(r.y()), Math.rint(r.z()));
        }
    }

    // ---------- Geometría ----------
    private static double producto(Punto3D a, Punto3D b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z();
    }

    private Punto3D girarEje(Punto3D p, int eje, double a) {
        return switch (eje) {
            case 0 -> p.rotarX(a);
            case 1 -> p.rotarY(a);
            default -> p.rotarZ(a);
        };
    }

    /** Pasa de coordenadas del cubo a coordenadas de pantalla según la orientación acumulada. */
    private Punto3D orientar(Punto3D p) {
        return new Punto3D(
                p.x() * orientacion[0].x() + p.y() * orientacion[1].x() + p.z() * orientacion[2].x(),
                p.x() * orientacion[0].y() + p.y() * orientacion[1].y() + p.z() * orientacion[2].y(),
                p.x() * orientacion[0].z() + p.y() * orientacion[1].z() + p.z() * orientacion[2].z());
    }

    /** Giro de capa en curso, orientación del cubo, giro de vista en curso e inclinación fija. */
    private Punto3D transformar(Punto3D p, boolean animada) {
        if (animada) p = girarEje(p, actual.eje(), angulo);
        p = orientar(p);
        if (vistaActual != null) p = girarEje(p, vistaActual.ejeVista(), anguloVista);
        return p.rotarX(INCLINACION_X).rotarY(INCLINACION_Y);
    }

    private double anchoCubo() {
        return menuVisible ? getWidth() - MENU_ANCHO : getWidth();
    }

    private double centroX() {
        return menuVisible ? MENU_ANCHO + anchoCubo() / 2.0 : getWidth() / 2.0;
    }

    private double escala() {
        return Math.min(anchoCubo(), getHeight()) / TAM_CUBO;
    }

    /** Perspectiva: lo lejano se ve más pequeño. */
    private Point2D.Double proyectar(Punto3D p) {
        double factor = DISTANCIA_CAMARA / (DISTANCIA_CAMARA + p.z());
        return new Point2D.Double(
                centroX() + p.x() * factor * escala(),
                getHeight() / 2.0 - p.y() * factor * escala());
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

    /** Extremos de la flecha de una pegatina, en el sentido en que gira su capa. */
    private Point2D.Double[] puntasFlecha(Pegatina p, Movimiento m, boolean animada) {
        double[] c = {p.x() + p.nx() * 0.5, p.y() + p.ny() * 0.5, p.z() + p.nz() * 0.5};
        double[] n = {p.nx(), p.ny(), p.nz()};
        int e = m.eje();

        // Velocidad de la pegatina = eje x posición
        double[] v = new double[3];
        v[(e + 1) % 3] = -c[(e + 2) % 3];
        v[(e + 2) % 3] = c[(e + 1) % 3];

        // Nos quedamos solo con la parte que va sobre la superficie de la pegatina
        double punto = v[0] * n[0] + v[1] * n[1] + v[2] * n[2];
        double largo = 0;
        for (int i = 0; i < 3; i++) {
            v[i] = (v[i] - punto * n[i]) * m.sentido();
            largo += v[i] * v[i];
        }
        largo = Math.sqrt(largo);
        if (largo < 0.01) return null; // pegatina central: no se desplaza

        double k = 0.25 / largo;
        Punto3D inicio = new Punto3D(c[0] - v[0] * k, c[1] - v[1] * k, c[2] - v[2] * k);
        Punto3D fin = new Punto3D(c[0] + v[0] * k, c[1] + v[1] * k, c[2] + v[2] * k);
        return new Point2D.Double[]{
                proyectar(transformar(inicio, animada)),
                proyectar(transformar(fin, animada))};
    }

    private boolean esCentro(Pegatina p) {
        return Math.abs(p.x()) + Math.abs(p.y()) + Math.abs(p.z()) == 1;
    }

    /** Letra que corresponde ahora mismo a la cara de esta pegatina central. */
    private Tecla caraEnPantalla(Pegatina p) {
        Punto3D n = orientar(new Punto3D(p.nx(), p.ny(), p.nz()));
        for (int i = 0; i < NUM_CARAS; i++) {
            if (producto(TECLAS[i].dir(), n) > 0.5) return TECLAS[i];
        }
        return null;
    }

    // ---------- Dibujo ----------

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        dibujarFondo(g2);
        dibujarCubo(g2);
        dibujarTextos(g2);
        Toolkit.getDefaultToolkit().sync();
    }

    private void dibujarFondo(Graphics2D g2) {
        if (fondo == null || getWidth() <= 0 || getHeight() <= 0) return;
        if (fondoEscalado == null || fondoEscalado.getWidth() != getWidth()
                || fondoEscalado.getHeight() != getHeight()) {
            fondoEscalado = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D b = fondoEscalado.createGraphics();
            b.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            b.drawImage(fondo, 0, 0, getWidth(), getHeight(), null);
            b.setColor(new Color(0, 0, 0, 120)); // velo oscuro para que se lea el texto
            b.fillRect(0, 0, getWidth(), getHeight());
            b.dispose();
        }
        g2.drawImage(fondoEscalado, 0, 0, null);
    }

    private void dibujarCubo(Graphics2D g2) {
        Movimiento resalte = actual != null ? actual : resaltado;
        double intensidad = actual != null ? 1 : brillo / (double) FRAMES_RESALTE;
        boolean mostrarEtiquetas = actual == null && vistaActual == null && cola.isEmpty();

        List<CaraVisible> visibles = new ArrayList<>();
        for (Pegatina p : cubo.pegatinas()) {
            boolean animada = actual != null && p.coordenada(actual.eje()) == actual.capa();

            // Si la cara mira hacia atrás, no se ve
            Punto3D normal = transformar(new Punto3D(p.nx(), p.ny(), p.nz()), animada);
            if (normal.z() >= 0) continue;

            Punto3D centro = transformar(
                    new Punto3D(p.x() + p.nx() * 0.5, p.y() + p.ny() * 0.5, p.z() + p.nz() * 0.5), animada);

            Color relleno = null, borde = null;
            Point2D.Double[] flecha = null;
            boolean resaltada = resalte != null && intensidad > 0
                    && p.coordenada(resalte.eje()) == resalte.capa();
            if (resaltada) {
                Color c = resalte.tecla().color();
                relleno = new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (120 * intensidad));
                borde = new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (255 * intensidad));
                if (actual != null) flecha = puntasFlecha(p, resalte, animada);
            }

            Tecla etiqueta = mostrarEtiquetas && esCentro(p) ? caraEnPantalla(p) : null;

            visibles.add(new CaraVisible(
                    contorno(p.esquinas(0.5), animada),   // fondo negro del cubito
                    contorno(p.esquinas(0.44), animada),  // pegatina de color
                    p.color(),
                    centro.z(),
                    relleno, borde, flecha, etiqueta,
                    proyectar(centro)));
        }

        // De lo más lejano a lo más cercano
        visibles.sort(Comparator.comparingDouble(CaraVisible::z).reversed());
        for (CaraVisible c : visibles) {
            g2.setColor(new Color(20, 20, 20));
            g2.fill(c.base());
            g2.setColor(c.color());
            g2.fill(c.pegatina());
            if (c.relleno() != null) {
                g2.setColor(c.relleno());
                g2.fill(c.base());
                g2.setColor(c.borde());
                g2.setStroke(new BasicStroke(3f));
                g2.draw(c.base());
            }
            if (c.flecha() != null) dibujarFlecha(g2, c.flecha()[0], c.flecha()[1]);
            if (c.etiqueta() != null) dibujarEtiqueta(g2, c.etiqueta(), c.centro());
        }
    }

    private void dibujarFlecha(Graphics2D g2, Point2D.Double a, Point2D.Double b) {
        double dx = b.x - a.x, dy = b.y - a.y;
        double largo = Math.hypot(dx, dy);
        if (largo < 8) return; // casi de canto: no se distingue
        double ux = dx / largo, uy = dy / largo;
        double h = Math.min(16, largo * 0.45);

        Path2D.Double f = new Path2D.Double();
        f.moveTo(a.x, a.y);
        f.lineTo(b.x, b.y);
        f.moveTo(b.x - ux * h - uy * h * 0.6, b.y - uy * h + ux * h * 0.6);
        f.lineTo(b.x, b.y);
        f.lineTo(b.x - ux * h + uy * h * 0.6, b.y - uy * h - ux * h * 0.6);

        g2.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(new Color(0, 0, 0, 150));
        g2.draw(f);
        g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(Color.WHITE);
        g2.draw(f);
    }

    private void dibujarEtiqueta(Graphics2D g2, Tecla t, Point2D.Double c) {
        double r = escala() * 0.24;
        Ellipse2D.Double circulo = new Ellipse2D.Double(c.x - r, c.y - r, 2 * r, 2 * r);
        g2.setColor(new Color(0, 0, 0, 170));
        g2.fill(circulo);
        g2.setColor(t.color());
        g2.setStroke(new BasicStroke(3f));
        g2.draw(circulo);

        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) (r * 1.2)));
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(t.letra(),
                (float) (c.x - fm.stringWidth(t.letra()) / 2.0),
                (float) (c.y + (fm.getAscent() - fm.getDescent()) / 2.0));
    }

    private void dibujarTextos(Graphics2D g2) {
        g2.setColor(Color.WHITE);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 30));
        String titulo = "CUBO RUBIK";
        g2.drawString(titulo, (float) (centroX() - g2.getFontMetrics().stringWidth(titulo) / 2.0), 45);

        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        String estado = "Último movimiento: " + ultimo + (cola.isEmpty() ? "" : "   (en cola: " + cola.size() + ")");
        g2.drawString(estado, (float) (centroX() - g2.getFontMetrics().stringWidth(estado) / 2.0), 70);

        if (avisoFrames > 0) {
            g2.setColor(new Color(255, 230, 120));
            g2.drawString(aviso, (float) (centroX() - g2.getFontMetrics().stringWidth(aviso) / 2.0), 95);
        }

        if (menuVisible) dibujarMenu(g2);
    }

    private void dibujarMenu(Graphics2D g2) {
        g2.setColor(new Color(0, 0, 0, 170));
        g2.fillRect(0, 0, MENU_ANCHO, getHeight());

        g2.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        FontMetrics fm = g2.getFontMetrics();
        int linea = fm.getHeight() + 4;
        int y = 35;

        g2.setColor(Color.WHITE);
        g2.drawString("MENU DE TECLADO", 20, y);
        y += linea * 2;

        for (Tecla t : TECLAS) {
            g2.setColor(t.color());
            g2.fillRoundRect(20, y - fm.getAscent(), 22, fm.getAscent() + 3, 6, 6);
            g2.setColor(Color.BLACK);
            g2.drawString(t.letra(), 27, y);
            g2.setColor(Color.WHITE);
            g2.drawString(t.descripcion(), 52, y);
            y += linea;
        }

        y += linea / 2;
        g2.setColor(Color.WHITE);
        for (String s : INFO) {
            g2.drawString(s, 20, y);
            y += linea;
        }
    }
}