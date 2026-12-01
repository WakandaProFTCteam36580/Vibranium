package org.firstinspires.ftc.teamcode;

import com.qualcomm.hardware.rev.RevHubOrientationOnRobot;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.CRServoImplEx;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.IMU;
import com.qualcomm.robotcore.hardware.PwmControl;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.hardware.ServoImplEx;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.teamcode.drive.AprilTagWebCam;
import org.firstinspires.ftc.vision.apriltag.AprilTagSingleDetection;

@Autonomous(name = "Autonomo BioBuzz - Nova Rota", group = "Competition")
public class Teste_Auto2 extends LinearOpMode {

    // =====================================================================
    // CALIBRAÇÃO DO ALINHAMENTO COM A APRILTAG
    // =====================================================================
    // Câmera: frente-ESQUERDA. Shooter: frente-DIREITA.
    // Distância lateral (câmera -> saída do shooter), na MESMA unidade do ftcPose
    // (padrão do SDK: polegadas). MEÇA NO ROBÔ.
    private static final double OFFSET_LATERAL_SHOOTER = 7.0;
    // Shooter à frente da câmera = positivo; atrás = negativo.
    private static final double OFFSET_FRONTAL_SHOOTER = 0.0;
    // Trim final em graus (positivo = vira mais p/ esquerda).
    private static final double AJUSTE_FINO_GRAUS = 0.0;
    // Se o robô girar para o lado errado ao alinhar, troque para -1.0
    private static final double SINAL_GIRO_TAG = 1.0;

    private static final double TOLERANCIA_ALINHAMENTO_GRAUS = 1.5;
    private static final int MAX_TENTATIVAS_ALINHAMENTO = 4;
    private static final int AMOSTRAS_TAG = 5;

    // =====================================================================
    // AJUSTES DA ROTA
    // =====================================================================
    // 1) Após 1º lançamento
    private static final double DISTANCIA_FRENTE_POS_LANC_1 = -10.0;
    private static final double GIRO_PEGAR_POLEN_GRAUS = -65.0;
    private static final double DISTANCIA_COLETA_POLENS_1 = 35.0;
    private static final double GIRO_ALINHAR_POS_POLEN_GRAUS = 65.0;
    private static final double DISTANCIA_FRENTE_ALINHADO = 15.0;

    // 2) Ré até o estacionamento
    private static final double DISTANCIA_RE_ESTACIONAMENTO_1 = 50.0;

    // 3) Diagonal para ler AprilTag e lançar
    private static final double GIRO_DIAGONAL_TAG_GRAUS = -135.0;
    private static final long TEMPO_LEITURA_TAG_MS = 1200;

    // 4) Após 2º lançamento
    private static final double AJUSTE_CONSERTO_POS_LANC_2_GRAUS = 135.0;
    private static final double DISTANCIA_ATE_FLOWER = 15.0;
    private static final double DISTANCIA_COLETA_FLOWER_POLENS = 25.0;
    private static final long TEMPO_INTAKE_FLOWER_MS = 1200;
    private static final double DISTANCIA_RE_ESTACIONAMENTO_FINAL = 50.0;

    private static final double MS_POR_POLEGADA = 45.0;
    private static final double POTENCIA_RETA = 0.5;
    private static final double KP_HEADING = 0.02;

    // Shooter / intake (mesmos parâmetros do TeleOp)
    private static final double POT_SHOOTER = 0.75;
    private static final double POT_SHOOTER_FREIO = -0.07;
    private static final long SHOOTER_SPINUP_MS = 1000;
    private static final long SHOOTER_FREIO_MS = 200;
    private static final double POT_INTAKE = 1.0;

    // Câmera e AprilTags
    private final AprilTagWebCam tagWebCam = new AprilTagWebCam();
    private boolean cameraAtiva = false;
    private int tagConfirmada = -1;
    private int ladoTravado = 0;          // 0 = livre, 1 = tags 30-33, 2 = tags 34-37
    private boolean temDadoTag = false;
    private double tagX = 0.0;            // + = direita da câmera
    private double tagY = 0.0;            // + = à frente da câmera

    // Motores e Servos
    private DcMotor motorDir;
    private DcMotor motorEsq;
    private DcMotor motorIt;
    private DcMotor motorSh;

    private CRServo servoLift;
    private Servo servoCatraca;
    private Servo servoFlw;

    private IMU imu;
    private double headingAlvoYaw = 0.0;

    private final ElapsedTime timerShooter = new ElapsedTime();
    private final ElapsedTime runtime = new ElapsedTime();

    // =====================================================================
    // ROTA PRINCIPAL
    // =====================================================================
    @Override
    public void runOpMode() {
        inicializarHardware();
        iniciarCamera();

        telemetry.addData("Status", "Aguardando PLAY e leitura da AprilTag (30-37)...");
        telemetry.update();

        while (!isStarted() && !isStopRequested()) {
            localizarAprilTags();

            if (tagConfirmada != -1) {
                String lado = (tagConfirmada <= 33) ? "LADO 1 (Tags 30-33)" : "LADO 2 (Tags 34-37)";
                telemetry.addData("Tag", lado + " - ID " + tagConfirmada);
                telemetry.addData("Tag X / Y", "%.1f / %.1f", tagX, tagY);
                telemetry.addData("Erro p/ shooter", "%.1f deg", calcularErroShooter(tagX, tagY));
            } else {
                telemetry.addData("Tag", "Nenhuma tag (30-37) detectada");
            }
            telemetry.addData("Yaw IMU", "%.1f deg", getAnguloAtual());
            telemetry.update();
        }

        waitForStart();

        if (opModeIsActive()) {
            imu.resetYaw();

            // Trava o lado da rota com a tag vista antes do PLAY
            ladoTravado = (tagConfirmada == -1) ? 0 : ladoDaTag(tagConfirmada);
            final double sentidoLado = (tagConfirmada >= 34 && tagConfirmada <= 37) ? -1.0 : 1.0;

            // ---------------------------------------------------------
            // 1. Alinha o SHOOTER com a AprilTag e faz o 1º lançamento
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "1 - Alinhando shooter pela AprilTag");
            telemetry.update();

            motorSh.setPower(POT_SHOOTER);
            timerShooter.reset();

            alinharShooterComTag(true);
            imu.resetYaw();
            headingAlvoYaw = 0.0;

            pararCamera();
            lancarElementos();

            // ---------------------------------------------------------
            // 2. Frente, vira p/ pegar pólen, vira p/ alinhar, frente
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "2 - Frente, vira pegar pólen, vira alinhar e frente");
            telemetry.update();

            andar(DISTANCIA_FRENTE_POS_LANC_1);
            sleep(100);

            double giroPegar = sentidoLado * GIRO_PEGAR_POLEN_GRAUS;
            girarPorAngulo(giroPegar);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroPegar);
            sleep(100);

            motorIt.setPower(POT_INTAKE);
            andar(DISTANCIA_COLETA_POLENS_1);
            motorIt.setPower(0.0);
            sleep(100);

            double giroAlinhar = sentidoLado * GIRO_ALINHAR_POS_POLEN_GRAUS;
            girarPorAngulo(giroAlinhar);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroAlinhar);
            sleep(100);

            andar(DISTANCIA_FRENTE_ALINHADO);
            sleep(100);

            // ---------------------------------------------------------
            // 3. Ré até o estacionamento
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "3 - Indo de ré para o estacionamento");
            telemetry.update();

            andar(-Math.abs(DISTANCIA_RE_ESTACIONAMENTO_1));
            sleep(120);

            // ---------------------------------------------------------
            // 4. Gira na diagonal, alinha o SHOOTER pela tag e faz o 2º lançamento
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "4 - Diagonal, alinhando shooter e lançando");
            telemetry.update();

            double giroDiagonal = sentidoLado * GIRO_DIAGONAL_TAG_GRAUS;
            girarPorAngulo(giroDiagonal);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroDiagonal);
            sleep(200);

            iniciarCamera();
            double giroAlinhamento = alinharShooterComTag(false);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroAlinhamento);
            pararCamera();

            lancarElementos();

            // ---------------------------------------------------------
            // 5. Se conserta, vai à flower, pega pólens e dá ré
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "5 - Conserta, vai à flower, pega pólens e dá ré");
            telemetry.update();

            double giroConserto = sentidoLado * AJUSTE_CONSERTO_POS_LANC_2_GRAUS;
            girarPorAngulo(giroConserto);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroConserto);
            sleep(100);

            andar(DISTANCIA_ATE_FLOWER);
            sleep(100);

            motorIt.setPower(POT_INTAKE);
            andar(DISTANCIA_COLETA_FLOWER_POLENS);
            sleep(TEMPO_INTAKE_FLOWER_MS);
            motorIt.setPower(0.0);
            sleep(100);

            andar(-Math.abs(DISTANCIA_RE_ESTACIONAMENTO_FINAL));
            sleep(120);

            // ---------------------------------------------------------
            // Fim
            // ---------------------------------------------------------
            pararCamera();
            pararTudo();
            telemetry.addData("Status", "Rota concluída!");
            telemetry.update();
        }
    }

    // =====================================================================
    // HARDWARE
    // =====================================================================
    private void inicializarHardware() {
        motorDir = hardwareMap.get(DcMotor.class, "motor_dir");
        motorEsq = hardwareMap.get(DcMotor.class, "motor_esq");
        motorIt = hardwareMap.get(DcMotor.class, "motor_it");
        motorSh = hardwareMap.get(DcMotor.class, "motor_sh");

        servoLift = hardwareMap.get(CRServo.class, "servo_lift");
        servoCatraca = hardwareMap.get(Servo.class, "servo_catraca");
        servoFlw = hardwareMap.get(Servo.class, "servo_flw");

        motorDir.setDirection(DcMotorSimple.Direction.REVERSE);
        motorEsq.setDirection(DcMotorSimple.Direction.FORWARD);
        motorIt.setDirection(DcMotorSimple.Direction.REVERSE);
        motorSh.setDirection(DcMotorSimple.Direction.REVERSE);

        motorDir.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        motorEsq.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        motorIt.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        if (servoLift instanceof CRServoImplEx) {
            ((CRServoImplEx) servoLift).setPwmRange(new PwmControl.PwmRange(500, 2500));
        }
        if (servoCatraca instanceof ServoImplEx) {
            ((ServoImplEx) servoCatraca).setPwmRange(new PwmControl.PwmRange(500, 2500));
        }
        if (servoFlw instanceof ServoImplEx) {
            ((ServoImplEx) servoFlw).setPwmRange(new PwmControl.PwmRange(500, 2500));
        }
        servoLift.setDirection(CRServo.Direction.REVERSE);
        servoCatraca.setDirection(Servo.Direction.REVERSE);

        imu = hardwareMap.get(IMU.class, "imu");
        IMU.Parameters parametrosImu = new IMU.Parameters(
                new RevHubOrientationOnRobot(
                        RevHubOrientationOnRobot.LogoFacingDirection.UP,
                        RevHubOrientationOnRobot.UsbFacingDirection.FORWARD
                )
        );
        imu.initialize(parametrosImu);
        imu.resetYaw();
    }

    // =====================================================================
    // CÂMERA E APRILTAGS
    // =====================================================================
    private void iniciarCamera() {
        if (!cameraAtiva) {
            tagWebCam.init(hardwareMap, telemetry);
            cameraAtiva = true;
        }
    }

    private void pararCamera() {
        if (cameraAtiva) {
            tagWebCam.stop();
            cameraAtiva = false;
        }
    }

    private int ladoDaTag(int id) {
        return (id <= 33) ? 1 : 2;
    }

    // Aceita só tags 30-37 e, depois do PLAY, só as do mesmo lado da rota
    private boolean tagValida(int id) {
        if (id < 30 || id > 37) return false;
        return ladoTravado == 0 || ladoDaTag(id) == ladoTravado;
    }

    // Leitura simples (usada antes do PLAY)
    private boolean localizarAprilTags() {
        if (!cameraAtiva) return false;

        tagWebCam.update();
        AprilTagSingleDetection d = tagWebCam.getFirstDetectedTag();

        if (d != null && tagValida(d.id)) {
            tagConfirmada = d.id;
            if (d.ftcPose != null) {
                tagX = d.ftcPose.x;
                tagY = d.ftcPose.y;
                temDadoTag = true;
            }
            return true;
        }
        return false;
    }

    // Leitura fresca: média de várias amostras para reduzir ruído
    private boolean lerTagFresca(long timeoutMs) {
        if (!cameraAtiva) return false;

        double somaX = 0.0;
        double somaY = 0.0;
        int n = 0;
        ElapsedTime t = new ElapsedTime();

        while (opModeIsActive() && t.milliseconds() < timeoutMs && n < AMOSTRAS_TAG) {
            tagWebCam.update();
            AprilTagSingleDetection d = tagWebCam.getFirstDetectedTag();
            if (d != null && d.ftcPose != null && tagValida(d.id)) {
                somaX += d.ftcPose.x;
                somaY += d.ftcPose.y;
                n++;
            }
            sleep(30);
        }

        if (n == 0) return false;

        tagX = somaX / n;
        tagY = somaY / n;
        temDadoTag = true;
        return true;
    }

    // Ângulo (graus) que o robô precisa girar para apontar o SHOOTER para a tag.
    // Positivo = girar p/ esquerda (anti-horário). x: + direita, y: + frente.
    private double calcularErroShooter(double x, double y) {
        double xRelShooter = x - OFFSET_LATERAL_SHOOTER;
        double yRelShooter = y - OFFSET_FRONTAL_SHOOTER;
        return Math.toDegrees(Math.atan2(-xRelShooter, yRelShooter)) + AJUSTE_FINO_GRAUS;
    }

    // Alinha em malha fechada: lê -> gira -> espera parar -> lê de novo.
    // Retorna o total girado (graus) para o chamador atualizar o headingAlvoYaw.
    private double alinharShooterComTag(boolean aceitarDadoAnterior) {
        double totalGiro = 0.0;
        double erroAnterior = Double.MAX_VALUE;

        for (int i = 0; i < MAX_TENTATIVAS_ALINHAMENTO && opModeIsActive(); i++) {
            boolean leu = lerTagFresca(TEMPO_LEITURA_TAG_MS);

            // Na 1ª tentativa, se não leu, usa a última leitura de antes do PLAY (robô não se mexeu)
            if (!leu && !(i == 0 && aceitarDadoAnterior && temDadoTag)) {
                telemetry.addData("Alinhamento", "Tag não encontrada, seguindo sem corrigir");
                telemetry.update();
                break;
            }

            double erro = calcularErroShooter(tagX, tagY);
            telemetry.addData("Alinhamento", "tentativa %d | erro %.1f deg | X %.1f Y %.1f",
                    i + 1, erro, tagX, tagY);
            telemetry.update();

            if (Math.abs(erro) <= TOLERANCIA_ALINHAMENTO_GRAUS) break;

            if (Math.abs(erro) > Math.abs(erroAnterior) + 1.0) {
                telemetry.addData("Alinhamento", "Erro AUMENTOU - confira SINAL_GIRO_TAG");
                telemetry.update();
                break;
            }
            erroAnterior = erro;

            double giro = SINAL_GIRO_TAG * erro;
            girarPorAngulo(giro);
            totalGiro += giro;
            sleep(200); // deixa o robô parar antes de ler de novo
        }
        return totalGiro;
    }

    // =====================================================================
    // SHOOTER
    // =====================================================================
    private void lancarElementos() {
        telemetry.addData("Etapa", "Lançando elementos");
        telemetry.update();

        motorSh.setPower(POT_SHOOTER);
        timerShooter.reset();
        while (opModeIsActive() && timerShooter.milliseconds() < SHOOTER_SPINUP_MS) {
            idle();
        }

        sleep(1000);

        motorSh.setPower(POT_SHOOTER_FREIO);
        sleep(SHOOTER_FREIO_MS);
        motorSh.setPower(0.0);
    }

    // =====================================================================
    // MOVIMENTOS BÁSICOS
    // =====================================================================
    private void andar(double polegadas) {
        if (polegadas == 0) return;

        double sinal = Math.signum(polegadas);
        long tempoMs = (long) (Math.abs(polegadas) * MS_POR_POLEGADA);

        runtime.reset();
        while (opModeIsActive() && runtime.milliseconds() < tempoMs) {
            double erro = normalizarAngulo(headingAlvoYaw - getAnguloAtual());
            double correcao = Math.max(-0.15, Math.min(0.15, erro * KP_HEADING));
            double potencia = sinal * POTENCIA_RETA;

            motorDir.setPower(potencia + correcao);
            motorEsq.setPower(potencia - correcao);
        }
        pararTracao();
    }

    private void girarPorAngulo(double grausAlvo) {
        double anguloInicial = getAnguloAtual();
        double erro = grausAlvo;

        runtime.reset();
        while (opModeIsActive() && Math.abs(erro) > 1.5 && runtime.seconds() < 3.5) {
            double delta = normalizarAngulo(getAnguloAtual() - anguloInicial);
            erro = grausAlvo - delta;

            double potencia = Math.max(0.22, Math.min(0.55, Math.abs(erro) * 0.015));

            if (erro > 0) {
                motorDir.setPower(potencia);
                motorEsq.setPower(-potencia);
            } else {
                motorDir.setPower(-potencia);
                motorEsq.setPower(potencia);
            }
        }
        pararTracao();
    }

    private void pararTracao() {
        motorDir.setPower(0.0);
        motorEsq.setPower(0.0);
    }

    private void pararTudo() {
        pararTracao();
        motorIt.setPower(0.0);
        motorSh.setPower(0.0);
        servoLift.setPower(0.0);
    }

    // =====================================================================
    // UTILITÁRIOS
    // =====================================================================
    private double getAnguloAtual() {
        return imu.getRobotYawPitchRollAngles().getYaw(AngleUnit.DEGREES);
    }

    private double normalizarAngulo(double angulo) {
        while (angulo > 180) angulo -= 360;
        while (angulo < -180) angulo += 360;
        return angulo;
    }
}