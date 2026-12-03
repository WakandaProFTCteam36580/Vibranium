package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.CRServoImplEx;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.PwmControl;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.hardware.ServoImplEx;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.teamcode.drive.AprilTagWebCam;
import org.firstinspires.ftc.vision.apriltag.AprilTagSingleDetection;

@TeleOp(name = "Teleoperado")
public class Teleoperado extends OpMode {

    //---------------------
    //NOMEANDO AS VÁRIAVEIS
    //---------------------

    //MOTORES
    public DcMotor motor_dir; //Porta de motor 0 (312 RPM)
    public DcMotor motor_esq; //Porta de motor 1 (312 RPM)
    public DcMotor motor_sh; //Porta de motor 2 (6 000 RPM)
    public DcMotor motor_it; //Porta de motor 3 (+/- 4 000 RPM)


    //SERVOS
    public CRServo servo_lift; //Porta de servos 0 (Speed)
    public Servo servo_catraca; //Porta de servo 1 (Torque)
    public Servo servo_flw; //Porta de servo 2 (Speed)
    public CRServo servo_shooter; //Porta 3 (Speed)


    //TEMPORIZADOR DO LIFT +
    public ElapsedTime subir_lift = new ElapsedTime();
    public boolean lift_subindo = false;
    public double tempop_lift = 46.7; //TEMPO DE ATIVAÇÃO (se for mudar pra 35cm = 81,725seg = 1min 21seg 725miseg

    //TEMPORIZADOR DO LIFT -
    public ElapsedTime descer_lift = new ElapsedTime();
    public boolean lift_descendo = false;
    public double tempon_lift = 46.7; //TEMPO DE ATIVAÇÃO


    //---------------------------------------------
    //ALINHAMENTO COM APRILTAG (GAMEPAD 1 - BOTÃO X)
    //---------------------------------------------
    private final AprilTagWebCam tagWebCam = new AprilTagWebCam();
    private boolean cameraAtiva = false;

    // Valor de X (ftcPose.x) que CADA tag mostra quando o robô está alinhado p/ lançar.
    // Índice = id - 30. USE OS MESMOS VALORES CALIBRADOS NO AUTÔNOMO.
    //                                          30   31   32   33   34   35   36   37
    private static final double[] TAG_X_ALVO = {7.0, 7.0, 7.0, 7.0, 7.0, 7.0, 7.0, 7.0};

    // Distância aproximada (mesma unidade do ftcPose) do robô até a tag ao lançar
    private static final double DISTANCIA_REF_TAG = 40.0;
    // Trim em graus (positivo = vira mais p/ esquerda)
    private static final double AJUSTE_FINO_GRAUS = 0.0;
    // Se girar para o lado errado, troque para -1.0
    private static final double SINAL_GIRO_TAG = 1.0;

    // Quanto menor, mais preciso (e mais chance de oscilar)
    private static final double TOLERANCIA_GRAUS = 2.0;
    // Correção BRUSCA: ganho alto + potência mínima alta
    private static final double KP_GIRO = 0.05;      // potência por grau de erro
    private static final double POT_MIN_GIRO = 0.30; // nunca gira mais fraco que isso
    private static final double POT_MAX_GIRO = 0.80;


    @Override
    public void init() {
        //IMPORTANDO AS VARIÁVEIS DOS SERVOS E DOS MOTORES
        motor_dir = hardwareMap.get(DcMotor.class, "motor_dir");
        motor_esq = hardwareMap.get(DcMotor.class, "motor_esq");
        motor_it = hardwareMap.get(DcMotor.class, "motor_it");
        motor_sh = hardwareMap.get(DcMotor.class, "motor_sh");

        //INVERTENDO O SENTIDO DO MOTOR DIREITO
        motor_dir.setDirection(DcMotorSimple.Direction.REVERSE);
        motor_it.setDirection(DcMotorSimple.Direction.REVERSE);
        motor_sh.setDirection(DcMotorSimple.Direction.REVERSE);

        //IMPORTANDO AS VARIÁVEIS DOS SERVOS
        servo_lift = hardwareMap.get(CRServo.class, "servo_lift");
        servo_catraca = hardwareMap.get(Servo.class, "servo_catraca");
        servo_flw = hardwareMap.get(Servo.class, "servo_flw");
        servo_shooter = hardwareMap.get(CRServo.class, "servo_shooter");

        //EXPANDINDO O RANGE PWM PARA OS SERVOS
        ((CRServoImplEx) servo_lift).setPwmRange(new PwmControl.PwmRange(500, 2500));
        ((ServoImplEx) servo_catraca).setPwmRange(new PwmControl.PwmRange(500, 2500));
        ((ServoImplEx) servo_flw).setPwmRange(new PwmControl.PwmRange(500, 2500));
        ((CRServoImplEx) servo_shooter).setPwmRange(new PwmControl.PwmRange(500, 2500));

        //INVERTENDO SENTIDO DOS SERVOS
        servo_lift.setDirection(CRServo.Direction.REVERSE);
        servo_shooter.setDirection(CRServo.Direction.REVERSE);

        //INICIANDO A CÂMERA DAS APRILTAGS
        tagWebCam.init(hardwareMap, telemetry);
        cameraAtiva = true;

        //MENSAGEM DE INICIALIZAÇÃO
        telemetry.addData("Vibranium", "pronto para arrasar!");
        telemetry.update();
    }


    @Override
    public void loop() {

        // ---------
        // GAMEPAD 1
        // ---------

        //=============================================================
        //-------------
        //MOTORES JUNTOS
        //-------------

        //.............
        //POSITIVAMENTE
        //.............
        if (gamepad1.a) {
            motor_dir.setPower(0.85);
            motor_esq.setPower(0.85);

            telemetry.addData("Vibranium", "tá voando!");
        }
        //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::

        //.............
        //NEGATIVAMENTE
        //.............
        else if (gamepad1.y) {
            motor_dir.setPower(-0.85);
            motor_esq.setPower(-0.85);

            telemetry.addData("Vibranium", "tá dando ré");
        }
        //=============================================================

        else {
            //-------------
            //MOTOR DIREITO
            //-------------

            //..............
            //TRAÇÃO EM -0.7
            //..............
            if (gamepad1.b && gamepad1.right_bumper) {
                motor_dir.setPower(-0.7);

                telemetry.addData("Motor Direito", "tá devagarzinho pra trás");
            }
            //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::

            //..............
            //TRAÇÃO EM +0.7
            //..............
            else if (gamepad1.right_bumper) {
                motor_dir.setPower(0.7);

                telemetry.addData("Motor Direito", "tá devagarzinho pra frente");
            }
            //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::

            //.........
            //ANALÓGICO
            //.........
            else {
                double motor_direito = -gamepad1.right_stick_y;
                motor_dir.setPower(motor_direito);

                telemetry.addData("Potência Direita", motor_direito);
            }
            //================================================================================

            //------------------------------------------------------------------------------------------------------
            //--------------
            //MOTOR ESQUERDO
            //--------------

            //..............
            //TRAÇÃO EM -0.7
            //..............
            if (gamepad1.b && gamepad1.left_bumper) {
                motor_esq.setPower(-0.7);

                telemetry.addData("Motor Esquerdo", "tá devagarzinho pra trás");
            }
            //:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::

            //.......................
            //TRAÇÃO ESQUERDO EM +0.7
            //.......................
            else if (gamepad1.left_bumper) {
                motor_esq.setPower(0.7);

                telemetry.addData("Motor Esquerdo", "tá devagarzinho pra frente");
            }
            //:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::

            //...................
            //TRAÇÃO NO ANALÓGICO
            //...................
            else {
                double motor_esquerdo = -gamepad1.left_stick_y;
                motor_esq.setPower(motor_esquerdo);

                telemetry.addData("Potência Esquerda", motor_esquerdo);
            }

        }
        //=====================================================================================









        //modificar a posição para achar a certa

        //================================================================

        //---------------
        //INTAKE AUXILIAR
        //---------------
        if (gamepad1.dpad_up) {
            servo_flw.setPosition(1.0);

            telemetry.addData("intake auxiliar", "descendo");
        }
        //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        else if (gamepad1.dpad_down) {
            servo_flw.setPosition(0.0);

            telemetry.addData("intake auxiliar", "subindo");
        }
        //================================================================


        //-------------------------------------------------------------------------------------------------------


        // ---------
        // GAMEPAD 2
        // ---------


        //==================================================================================

        //-------------------
        //CONTROLE DO SHOOTER
        //-------------------
        if (gamepad2.right_bumper) {
            motor_sh.setPower(0.78);
            servo_shooter.setPower(1.0);

            telemetry.addData("Shooter", "usando o jutsu bola de fogo em 78%");
        }
        //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        else if (gamepad2.left_bumper) {
            motor_sh.setPower(-0.07);
            servo_shooter.setPower(0);
            telemetry.addData("Shooter", "parando o jutsu bola de fogo");
        }
        //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        else {
            motor_sh.setPower(0);
        }
        //==================================================================================

        //========================================================================================================================

        //--------------
        //PARANDO O LIFT
        //--------------
        if (gamepad2.x) {
            lift_descendo = false;
            lift_subindo = false;
            servo_lift.setPower(0.0);
        }
        //===================================================================

        //------------------
        //CONTROLE DO LIFT -
        //------------------
        if (gamepad2.dpad_down && !lift_descendo) {
            descer_lift.reset();
            lift_descendo = true;
            lift_subindo = false;
            servo_lift.setPower(-1.0);
        }
        //:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        if (lift_descendo && descer_lift.seconds() >= tempon_lift) {
            servo_lift.setPower(0.0);
            lift_descendo = false;
        }
        //:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        if (lift_descendo){
            telemetry.addData("Lift", "descendo (tempo: " + String.format("%.1f", descer_lift.seconds()) + "s)");
        }
        //=====================================================================================================================

        //------------------
        //CONTROLE DO LIFT +
        //------------------
        if (gamepad2.dpad_up && !lift_subindo) {
            subir_lift.reset();
            lift_subindo = true;
            lift_descendo = false;
            servo_lift.setPower(1.0);
        }
        //:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        if (lift_subindo && subir_lift.seconds() >= tempop_lift) {
            servo_lift.setPower(0.0);
            lift_subindo = false;
        }
        //:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        if (lift_subindo){
            telemetry.addData("Lift", "subindo (tempo: " + String.format("%.1f", subir_lift.seconds()) + "s)");
        }
        //===================================================================================================================
        //----------------------------------
        //PROGRAMANDO A PORTA DO ARMAZENADOR
        //----------------------------------
        if (gamepad2.dpad_right) {
            servo_catraca.setPosition(0.35); //Deitado

            telemetry.addData("entrada para a flower", "aberta"); //VER SE É PRO SHOOTER OU PRA FLOWER
        }
        //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        else if (gamepad2.dpad_left) {
            servo_catraca.setPosition(0.65); //Em pé

            telemetry.addData("entrada para o shooter", "aberta"); //VER SE É PRA FLOWER OU PRO SHOOTER
        }
        //=====================================================================

        //=====================================================================

        //------------------
        //CONTROLE DO INTAKE
        //------------------
        if (gamepad2.a) {
            motor_it.setPower(1.0);

            telemetry.addData("Intake", "sugando tudo!");
        }
        //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        else if (gamepad2.b) {
            motor_it.setPower(-1.0);

            telemetry.addData("Intake", "cuspindo as esferas?!");
        }
        //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
        else {
            motor_it.setPower(0);
        }
        //====================================================================

        //=====================================================================
        //-------------------------------------------
        //ALINHAMENTO COM APRILTAG (SEGURAR X - GAMEPAD 1)
        //-------------------------------------------
        // Fica por último de propósito: sobrescreve a potência dos motores de
        // tração só enquanto o X estiver pressionado. Ao soltar, o controle
        // manual acima volta a valer no mesmo instante.
        if (gamepad1.x) {
            alinharComAprilTag();
        }
        //=====================================================================

        //ATUALIZANDO TODAS AS TELEMETRIAS
        telemetry.update();
    }

    @Override
    public void stop() {
        motor_dir.setPower(0.0);
        motor_esq.setPower(0.0);
        if (cameraAtiva) {
            tagWebCam.stop();
            cameraAtiva = false;
        }
    }

    // =====================================================================
    // ALINHAMENTO COM APRILTAG
    // =====================================================================
    // Chamado a cada ciclo enquanto o X está pressionado.
    // Lê a tag, calcula o erro em X (descontado o alvo da tag) e gira
    // de forma brusca até zerar. Sem tag à vista, fica parado.
    private void alinharComAprilTag() {
        tagWebCam.update();
        AprilTagSingleDetection d = tagWebCam.getFirstDetectedTag();

        if (d == null || d.ftcPose == null || d.id < 30 || d.id > 37) {
            motor_dir.setPower(0.0);
            motor_esq.setPower(0.0);
            telemetry.addData("AprilTag", "procurando... (nenhuma tag 30-37 à vista)");
            return;
        }

        double erroX = d.ftcPose.x - TAG_X_ALVO[d.id - 30];
        double erroGraus = SINAL_GIRO_TAG
                * (Math.toDegrees(Math.atan2(-erroX, DISTANCIA_REF_TAG)) + AJUSTE_FINO_GRAUS);

        telemetry.addData("AprilTag", "ID %d | X %.1f | erro X %.1f | erro %.1f graus",
                d.id, d.ftcPose.x, erroX, erroGraus);

        if (Math.abs(erroGraus) <= TOLERANCIA_GRAUS) {
            motor_dir.setPower(0.0);
            motor_esq.setPower(0.0);
            telemetry.addData("AprilTag", "ALINHADO");
            return;
        }

        // Correção brusca: potência proporcional, mas nunca abaixo do mínimo
        double pot = Math.abs(erroGraus) * KP_GIRO;
        pot = Math.max(POT_MIN_GIRO, Math.min(POT_MAX_GIRO, pot));
        pot *= Math.signum(erroGraus); // erro positivo = girar para a esquerda

        motor_dir.setPower(pot);
        motor_esq.setPower(-pot);
    }
}