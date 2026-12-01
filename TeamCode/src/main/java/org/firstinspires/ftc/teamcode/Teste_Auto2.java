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
    // AJUSTES RÁPIDOS DE CALIBRAÇÃO
    // =====================================================================
    // Mantenha o sinal que você já corrigiu na pista para o alinhamento da tag
    private static final double INVERTER_YAW_TAG = -1.0;

    // Compensação do deslocamento lateral do conjunto
    private static final double COMPENSACAO_DESLOCAMENTO_GRAUS = -3.0;

    // 1) Pós-lançamento: anda um pouquinho -> esq 90° -> anda p/ pegar pólen -> esq 90°
    private static final double DISTANCIA_FRENTE_POS_LANCAMENTO = 10.0;
    private static final double GIRO_ESQ_1_COLETA_GRAUS = -90.0;
    private static final double DISTANCIA_COLETA_POLENS = 45.0;
    private static final double GIRO_ESQ_2_COLETA_GRAUS = -90.0;

    // 2) Ré até o estacionamento -> dir -> "pra frente de ré" -> dir
    private static final double DISTANCIA_RE_ESTACIONAMENTO = 65.0;
    private static final double GIRO_DIR_POS_ESTACIONAMENTO_GRAUS = 90.0;
    private static final double DISTANCIA_FRENTE_DE_RE = 20.0;
    private static final double GIRO_DIR_2_POS_ESTACIONAMENTO_GRAUS = 90.0;

    // 3) Captura da flower e sequência final (mantida)
    private static final double GIRO_DIREITA_FINAL_GRAUS = -90.0;
    private static final double DISTANCIA_FRENTE_FINAL = 22.0;
    private static final double GIRO_ESQUERDA_ALINHAR_GRAUS = 90.0;
    private static final long TEMPO_LEITURA_TAG_MS = 1200;
    private static final long TEMPO_INTAKE_FINAL_MS = 1500;

    private static final double GIRO_ESQUERDA_FINAL_90_GRAUS = 90.0;
    private static final double DISTANCIA_FRENTE_POS_90 = 20.0;

    private static final double MS_POR_POLEGADA = 45.0;
    private static final double POTENCIA_RETA = 0.5;
    private static final double KP_HEADING = 0.02;

    // Shooter / lift / intake (mesmos parâmetros do TeleOp)
    private static final double POT_SHOOTER = 0.75;
    private static final double POT_SHOOTER_FREIO = -0.07;
    private static final long SHOOTER_SPINUP_MS = 1000;
    private static final long SHOOTER_FREIO_MS = 200;
    private static final double POT_INTAKE = 1.0;

    // Câmera e AprilTags
    private final AprilTagWebCam tagWebCam = new AprilTagWebCam();
    private boolean cameraAtiva = false;
    private int tagConfirmada = -1;
    private double anguloTagYaw = 0.0;
    private boolean leuAnguloValido = false;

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
                telemetry.addData("Yaw Tag", "%.1f deg", anguloTagYaw);
            } else {
                telemetry.addData("Tag", "Nenhuma tag (30-37) detectada");
            }
            telemetry.addData("Yaw IMU", "%.1f deg", getAnguloAtual());
            telemetry.update();
        }

        waitForStart();

        if (opModeIsActive()) {
            imu.resetYaw();
            localizarAprilTags();

            // 1. Liga shooter e corrige alinhamento com base na AprilTag
            ligarShooter();
            alinharComAprilTag();
            pararCamera();

            // 2. Efetua o lançamento
            lancarElementos();

            // 3. Anda um pouquinho, vira esq 90°, anda pegando pólen e vira esq 90° de novo
            avancarEsq90PegarPolenEsq90();

            // 4. Vai de ré até o estacionamento, vira dir, anda "pra frente de ré" e vira dir
            reEstacionamentoDirFrenteDeReEDir();

            // 5. Captura da flower (mantida)
            sequenciaFinalTagLancamentoEIntake();

            // 6. Giro final de 90° à esquerda e avanço (mantido)
            virarEsquerda90EAndarFrente();

            pararCamera();
            pararTudo();
            telemetry.addData("Status", "Rota concluída!");
            telemetry.update();
        }
    }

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

    private boolean localizarAprilTags() {
        if (!cameraAtiva) return false;

        tagWebCam.update();
        AprilTagSingleDetection deteccao = tagWebCam.getFirstDetectedTag();

        if (deteccao != null && deteccao.id >= 30 && deteccao.id <= 37) {
            tagConfirmada = deteccao.id;
            if (deteccao.ftcPose != null) {
                anguloTagYaw = deteccao.ftcPose.yaw;
                leuAnguloValido = true;
            }
            return true;
        }
        return false;
    }

    private void aguardarLeituraAprilTag() {
        iniciarCamera();
        leuAnguloValido = false;
        ElapsedTime timerLeitura = new ElapsedTime();
        while (opModeIsActive() && timerLeitura.milliseconds() < TEMPO_LEITURA_TAG_MS) {
            if (localizarAprilTags() && leuAnguloValido) {
                break;
            }
            idle();
        }
    }

    private void alinharComAprilTag() {
        telemetry.addData("Etapa", "1 - Corrigindo alinhamento pela AprilTag");
        telemetry.update();

        double ajuste = COMPENSACAO_DESLOCAMENTO_GRAUS;
        if (leuAnguloValido && Math.abs(anguloTagYaw) > 1.5) {
            ajuste += (INVERTER_YAW_TAG * anguloTagYaw);
        }

        girarPorAngulo(ajuste);
        sleep(150);

        imu.resetYaw();
        headingAlvoYaw = 0.0;
    }

    private void ligarShooter() {
        motorSh.setPower(POT_SHOOTER);
        timerShooter.reset();
    }

    private void lancarElementos() {
        telemetry.addData("Etapa", "2 - Efetuando lançamento");
        telemetry.update();

        ligarShooter();
        while (opModeIsActive() && timerShooter.milliseconds() < SHOOTER_SPINUP_MS) {
            idle();
        }

        sleep(1000);

        motorSh.setPower(POT_SHOOTER_FREIO);
        sleep(SHOOTER_FREIO_MS);
        motorSh.setPower(0.0);
    }

    private void avancarEsq90PegarPolenEsq90() {
        telemetry.addData("Etapa", "3 - Frente, esq 90°, pegar pólen e esq 90°");
        telemetry.update();

        double sentidoLado = (tagConfirmada >= 34 && tagConfirmada <= 37) ? -1.0 : 1.0;

        // Anda para frente um pouquinho após o lançamento
        andar(DISTANCIA_FRENTE_POS_LANCAMENTO);
        sleep(100);

        // Vira para a esquerda 90°
        double giroEsq1 = sentidoLado * GIRO_ESQ_1_COLETA_GRAUS;
        girarPorAngulo(giroEsq1);
        headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroEsq1);
        sleep(120);

        // Anda para frente para pegar pólen com o intake ligado
        motorIt.setPower(POT_INTAKE);
        andar(DISTANCIA_COLETA_POLENS);
        motorIt.setPower(0.0);
        sleep(100);

        // Vira para a esquerda de novo 90°
        double giroEsq2 = sentidoLado * GIRO_ESQ_2_COLETA_GRAUS;
        girarPorAngulo(giroEsq2);
        headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroEsq2);
        sleep(120);
    }

    private void reEstacionamentoDirFrenteDeReEDir() {
        telemetry.addData("Etapa", "4 - Ré até estacionamento, dir, frente de ré e dir");
        telemetry.update();

        double sentidoLado = (tagConfirmada >= 34 && tagConfirmada <= 37) ? -1.0 : 1.0;

        // Vai de ré até o estacionamento
        andar(-DISTANCIA_RE_ESTACIONAMENTO);
        sleep(120);

        // Vira para a direita
        double giroDir1 = sentidoLado * GIRO_DIR_POS_ESTACIONAMENTO_GRAUS;
        girarPorAngulo(giroDir1);
        headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroDir1);
        sleep(100);

        // Vai "pra frente de ré"
        andar(-DISTANCIA_FRENTE_DE_RE);
        sleep(100);

        // Vira para a direita
        double giroDir2 = sentidoLado * GIRO_DIR_2_POS_ESTACIONAMENTO_GRAUS;
        girarPorAngulo(giroDir2);
        headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroDir2);
        sleep(120);
    }

    private void sequenciaFinalTagLancamentoEIntake() {
        telemetry.addData("Etapa", "5 - Captura da flower (tag, lançar e intake)");
        telemetry.update();

        double sentidoLado = (tagConfirmada >= 34 && tagConfirmada <= 37) ? -1.0 : 1.0;

        double giroDireita = sentidoLado * GIRO_DIREITA_FINAL_GRAUS;
        girarPorAngulo(giroDireita);
        headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroDireita);
        sleep(100);

        andar(DISTANCIA_FRENTE_FINAL);
        sleep(100);

        double giroEsquerda = sentidoLado * GIRO_ESQUERDA_ALINHAR_GRAUS;
        girarPorAngulo(giroEsquerda);
        headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroEsquerda);
        sleep(100);

        aguardarLeituraAprilTag();
        if (leuAnguloValido && Math.abs(anguloTagYaw) > 1.5) {
            double correcaoTag = (INVERTER_YAW_TAG * anguloTagYaw) + COMPENSACAO_DESLOCAMENTO_GRAUS;
            girarPorAngulo(correcaoTag);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + correcaoTag);
            sleep(100);
        }

        lancarElementos();

        motorIt.setPower(POT_INTAKE);
        sleep(TEMPO_INTAKE_FINAL_MS);
        motorIt.setPower(0.0);
    }

    private void virarEsquerda90EAndarFrente() {
        telemetry.addData("Etapa", "6 - Virando 90 deg para a esquerda e andando para frente");
        telemetry.update();

        double sentidoLado = (tagConfirmada >= 34 && tagConfirmada <= 37) ? -1.0 : 1.0;
        double giro90 = sentidoLado * GIRO_ESQUERDA_FINAL_90_GRAUS;

        girarPorAngulo(giro90);
        headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giro90);
        sleep(100);

        andar(DISTANCIA_FRENTE_POS_90);
    }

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

    private double getAnguloAtual() {
        return imu.getRobotYawPitchRollAngles().getYaw(AngleUnit.DEGREES);
    }

    private double normalizarAngulo(double angulo) {
        while (angulo > 180) angulo -= 360;
        while (angulo < -180) angulo += 360;
        return angulo;
    }
}