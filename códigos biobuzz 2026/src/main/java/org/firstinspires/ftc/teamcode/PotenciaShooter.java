package org.firstinspires.ftc.teamcode;

// Tabelas distância da AprilTag -> potência do shooter.
// Usadas pelo Teleoperado e pelo Autônomo: calibre aqui, em um lugar só.
public class PotenciaShooter {

    // Distâncias em ORDEM CRESCENTE (ftcPose.range, mesma unidade da telemetria).
    // VALORES DE EXEMPLO: troque pelos medidos.

    // ---- NÉCTAR (teleop, right_bumper) ----
    private static final double[] DISTANCIAS = {30.0, 45.0, 60.0, 75.0};
    private static final double[] POTENCIAS  = {0.66, 0.78, 0.90, 1.00};

    // ---- PÓLEN (autônomo) ----
    // Base: 0.75, a potência que o autônomo já usava. As variações em volta dela
    // são só exemplo: troque pelas potências que acertam em cada distância.
    private static final double[] DISTANCIAS_POLEN = {30.0, 45.0, 60.0, 75.0};
    private static final double[] POTENCIAS_POLEN  = {0.65, 0.70, 0.75, 0.80};

    public static double calcular(double distancia) {
        return interpolar(DISTANCIAS, POTENCIAS, distancia);
    }

    public static double calcularPolen(double distancia) {
        return interpolar(DISTANCIAS_POLEN, POTENCIAS_POLEN, distancia);
    }

    // Interpolação linear entre os pontos; fora da faixa, usa o ponto mais próximo
    private static double interpolar(double[] xs, double[] ys, double x) {
        int n = xs.length;
        if (x <= xs[0]) return ys[0];
        if (x >= xs[n - 1]) return ys[n - 1];

        for (int i = 0; i < n - 1; i++) {
            if (x <= xs[i + 1]) {
                double f = (x - xs[i]) / (xs[i + 1] - xs[i]);
                return ys[i] + f * (ys[i + 1] - ys[i]);
            }
        }
        return ys[n - 1];
    }
}