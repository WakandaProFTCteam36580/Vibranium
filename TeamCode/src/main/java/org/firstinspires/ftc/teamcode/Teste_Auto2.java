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
    // CALIBRAÇÃO DO ALINHAMENTO COM A APRILTAG (SÓ EIXO X)
    // =====================================================================
    // A câmera fica logo abaixo do shooter, ALINHADA com ele. Então, com o shooter
    // mirado certo, a tag deve aparecer perto do centro (X perto de 0).
    // Valor de X (ftcPose.x) que CADA tag deve mostrar quando o robô está
    // perfeitamente alinhado para lançar. Índice = id - 30.
    // RECALIBRE: os valores antigos eram da câmera em outra posição.
    //                                          30   31   32   33   34   35   36   37
    private static final double[] TAG_X_ALVO = {0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0};

    // Distância aproximada (mesma unidade do ftcPose) do robô até a tag na hora de lançar.
    // Só converte o erro de X em graus. O Y lido NÃO é usado.
    private static final double DISTANCIA_REF_TAG = 40.0;

    // Trim final em graus (positivo = vira mais p/ esquerda).
    private static final double AJUSTE_FINO_GRAUS = 0.0;
    // Se o robô girar para o lado errado ao alinhar, troque para -1.0
    private static final double SINAL_GIRO_TAG = 1.0;

    private static final double TOLERANCIA_ALINHAMENTO_GRAUS = 3;
    private static final int MAX_TENTATIVAS_ALINHAMENTO = 4;
    private static final int AMOSTRAS_TAG = 5;

    // =====================================================================
    // CATRACA (porta entre o intake e o shooter)
    // Fechada = pólens acumulam no intake. Aberta = passam direto p/ o shooter.
    // Posições iguais às do teleop (dpad_left = 0.65 abre p/ shooter).
    // CONFIRA no robô qual posição é aberta e qual é fechada.
    // =====================================================================
    private static final double CATRACA_ABERTA = 0.65;
    private static final double CATRACA_FECHADA = 0.35;
    // Tempo para o servo chegar na posição (ms)
    private static final long TEMPO_CATRACA_MS = 300;
    // Tempo com intake empurrando os pólens para o shooter durante o lançamento (ms)
    private static final long TEMPO_ALIMENTACAO_MS = 1500;

    // =====================================================================
    // BUSCA DA APRILTAG GIRANDO (etapa 4)
    // =====================================================================
    private static final double PASSO_BUSCA_GRAUS = 12.0;
    private static final double LIMITE_BUSCA_GRAUS = 45.0;
    // Primeiro sentido da busca: 1.0 = esquerda, -1.0 = direita
    private static final double SENTIDO_BUSCA_INICIAL = 1.0;
    private static final long TEMPO_LEITURA_BUSCA_MS = 400;

    // =====================================================================
    // AJUSTES DA ROTA
    // =====================================================================
    // 1) Após 1º lançamento
    private static final double DISTANCIA_FRENTE_POS_LANC_1 = -15.0;
    private static final double GIRO_PEGAR_POLEN_GRAUS = -90.0;
    private static final double DISTANCIA_COLETA_POLENS_1 = 30.0;
    private static final double GIRO_ALINHAR_POS_POLEN_GRAUS = 70.0;
    private static final double DISTANCIA_FRENTE_ALINHADO = 20.0;
    // Avanço curto após o intake, antes da curva para a esquerda
    private static final double DISTANCIA_FRENTE_POS_CURVA_DIREITA = -20.0;

    private static final double GIRO_CURVA_ESQUERDA_POS_ALINHADO = 13.0;

    // 2) Ré até o estacionamento
    private static final double DISTANCIA_RE_ESTACIONAMENTO_1 = 65.0;

    // 3) Diagonal para ler AprilTag e lançar
    private static final double GIRO_DIAGONAL_TAG_GRAUS = -135.0;
    private static final long TEMPO_LEITURA_TAG_MS = 1200;

    // 4) Após 2º lançamento
    private static final double AJUSTE_CONSERTO_POS_LANC_2_GRAUS = 120.0;
    private static final double DISTANCIA_ATE_FLOWER = 50.0;
    private static final long TEMPO_INTAKE_FLOWER_MS = 1200;
    private static final double DISTANCIA_RE_ESTACIONAMENTO_FINAL = 25.0;

    private static final double GIRO_FINAL = 25;

    private static final double MS_POR_POLEGADA = 45.0;
    private static final double POTENCIA_RETA = 0.5;
    private static final double KP_HEADING = 0.02;

    // Shooter / intake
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
    private double tagX = 0.0;            // X bruto da última leitura (telemetria)
    private double erroXMedio = 0.0;      // erro em X já descontado o alvo de cada tag
    private boolean achouTagNaBusca = false;

    // Motores e Servos
    private DcMotor motorDir;
    private DcMotor motorEsq;
    private DcMotor motorIt;
    private DcMotor motorSh;

    private CRServo servoitEsq;
    private CRServo servoitDir;
    private Servo servoCatraca;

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
                telemetry.addData("X lido / X alvo", "%.1f / %.1f", tagX, alvoXDaTag(tagConfirmada));
                telemetry.addData("Erro X", "%.1f", erroXMedio);
                telemetry.addData("Erro p/ shooter", "%.1f deg", calcularErroShooter(erroXMedio));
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
            // 2. Frente, vira p/ pegar pólen, vira p/ alinhar, frente e curva esquerda
            //    (catraca fechada: os pólens acumulam no intake)
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "2 - Frente, pólen, alinhar, frente e curva");
            telemetry.update();

            modoColeta();
            andar(DISTANCIA_FRENTE_POS_LANC_1);
            sleep(1);

            double giroPegar = sentidoLado * GIRO_PEGAR_POLEN_GRAUS;
            girarPorAngulo(giroPegar);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroPegar);
            sleep(1);

            andar(DISTANCIA_COLETA_POLENS_1);
            sleep(1);

            double giroAlinhar = sentidoLado * GIRO_ALINHAR_POS_POLEN_GRAUS;
            girarPorAngulo(giroAlinhar);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroAlinhar);
            sleep(1);

            andar(DISTANCIA_FRENTE_ALINHADO);
            sleep(1);

            ligarIntake(POT_INTAKE);
            sleep(2000);
            ligarIntake(0.0);
            sleep(1);

            andar(DISTANCIA_FRENTE_POS_CURVA_DIREITA);
            sleep(1);

            double giroCurvaEsquerda = sentidoLado * GIRO_CURVA_ESQUERDA_POS_ALINHADO;
            girarPorAngulo(giroCurvaEsquerda);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroCurvaEsquerda);
            sleep(1);

            // ---------------------------------------------------------
            // 3. Ré até o estacionamento
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "3 - Indo de ré para o estacionamento");
            telemetry.update();

            andar(-Math.abs(DISTANCIA_RE_ESTACIONAMENTO_1));
            sleep(12);

            // ---------------------------------------------------------
            // 4. Gira na diagonal, PROCURA a tag girando, alinha o SHOOTER e lança
            //    Se não achar a tag em toda a varredura, lança mesmo assim.
            // ---------------------------------------------------------
            telemetry.addData("Etapa", "4 - Diagonal, procurando tag, alinhando e lançando");
            telemetry.update();

            double giroDiagonal = sentidoLado * GIRO_DIAGONAL_TAG_GRAUS;
            girarPorAngulo(giroDiagonal);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroDiagonal);
            sleep(2);

            iniciarCamera();

            // 4a) Busca girando (volta à posição inicial se não achar)
            achouTagNaBusca = false;
            double giroBusca = procurarTagGirando();
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroBusca);

            // 4b) Se achou, alinha pelo erro em X (média das leituras)
            if (achouTagNaBusca) {
                double giroAlinhamento = alinharShooterComTag(false);
                headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroAlinhamento);
            } else {
                telemetry.addData("Etapa 4", "Tag NAO encontrada na busca - lançando mesmo assim");
                telemetry.update();
            }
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
            sleep(1);

            andar(DISTANCIA_ATE_FLOWER);
            sleep(1);
            ligarIntake(POT_INTAKE);
            sleep(TEMPO_INTAKE_FLOWER_MS);
            ligarIntake(0.0);
            andar(-8);
            girarPorAngulo(GIRO_FINAL);
            sleep(1);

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

        servoitDir = hardwareMap.get(CRServo.class, "servoit_dir");
        servoitEsq = hardwareMap.get(CRServo.class, "servoit_esq");
        servoCatraca = hardwareMap.get(Servo.class, "servo_catraca");

        motorDir.setDirection(DcMotorSimple.Direction.REVERSE);
        motorEsq.setDirection(DcMotorSimple.Direction.FORWARD);
        motorIt.setDirection(DcMotorSimple.Direction.REVERSE);
        motorSh.setDirection(DcMotorSimple.Direction.REVERSE);

        motorDir.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        motorEsq.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        motorIt.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        if (servoitDir instanceof CRServoImplEx) {
            ((CRServoImplEx) servoitDir).setPwmRange(new PwmControl.PwmRange(500, 2500));
        }
        if (servoitEsq instanceof CRServoImplEx) {
            ((CRServoImplEx) servoitEsq).setPwmRange(new PwmControl.PwmRange(500, 2500));
        }
        if (servoCatraca instanceof ServoImplEx) {
            ((ServoImplEx) servoCatraca).setPwmRange(new PwmControl.PwmRange(500, 2500));
        }
        // Mesmas direções do teleop (a catraca NÃO é invertida)
        servoitEsq.setDirection(CRServo.Direction.REVERSE);

        // Catraca começa fechada: pólens ficam acumulados no intake
        servoCatraca.setPosition(CATRACA_FECHADA);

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

    // X alvo calibrado da tag (id deve estar entre 30 e 37)
    private double alvoXDaTag(int id) {
        return TAG_X_ALVO[id - 30];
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
                erroXMedio = d.ftcPose.x - alvoXDaTag(d.id);
                temDadoTag = true;
            }
            return true;
        }
        return false;
    }

    // Leitura fresca: média do ERRO EM X (x lido - alvo da tag) de várias amostras.
    // Como cada amostra já é descontada do alvo da própria tag, ler 34 e 35
    // alternadamente não desloca a média.
    private boolean lerTagFresca(long timeoutMs) {
        if (!cameraAtiva) return false;

        double somaErroX = 0.0;
        double somaX = 0.0;
        int n = 0;
        ElapsedTime t = new ElapsedTime();

        while (opModeIsActive() && t.milliseconds() < timeoutMs && n < AMOSTRAS_TAG) {
            tagWebCam.update();
            AprilTagSingleDetection d = tagWebCam.getFirstDetectedTag();
            if (d != null && d.ftcPose != null && tagValida(d.id)) {
                somaErroX += d.ftcPose.x - alvoXDaTag(d.id);
                somaX += d.ftcPose.x;
                n++;
            }
            sleep(30);
        }

        if (n == 0) return false;

        erroXMedio = somaErroX / n;
        tagX = somaX / n;
        temDadoTag = true;
        return true;
    }

    // Procura a tag girando em passos: primeiro para um lado (até LIMITE_BUSCA_GRAUS),
    // depois para o outro (até 2 x LIMITE_BUSCA_GRAUS).
    // - Achou: para de girar, marca achouTagNaBusca = true e retorna o giro feito.
    // - Não achou: volta à posição inicial, achouTagNaBusca fica false e retorna 0.
    private double procurarTagGirando() {
        double totalGiro = 0.0;

        telemetry.addData("Busca", "Lendo na posição atual...");
        telemetry.update();
        if (lerTagFresca(TEMPO_LEITURA_BUSCA_MS)) {
            achouTagNaBusca = true;
            return 0.0;
        }

        double sentido = SENTIDO_BUSCA_INICIAL;
        for (int fase = 0; fase < 2; fase++) {
            double limiteFase = (fase == 0) ? LIMITE_BUSCA_GRAUS : 2.0 * LIMITE_BUSCA_GRAUS;
            double giradoNaFase = 0.0;

            while (opModeIsActive() && giradoNaFase < limiteFase) {
                double passo = Math.min(PASSO_BUSCA_GRAUS, limiteFase - giradoNaFase);
                double giro = sentido * passo;

                girarPorAngulo(giro);
                totalGiro += giro;
                giradoNaFase += passo;
                sleep(150); // deixa o robô parar antes de ler

                telemetry.addData("Busca", "girado %.0f graus | procurando tag...", totalGiro);
                telemetry.update();

                if (lerTagFresca(TEMPO_LEITURA_BUSCA_MS)) {
                    achouTagNaBusca = true;
                    return totalGiro;
                }
            }
            sentido = -sentido;
        }

        // Não achou: volta para a posição em que estava antes da busca
        if (opModeIsActive()) {
            girarPorAngulo(-totalGiro);
            sleep(100);
        }
        return 0.0;
    }

    // Ângulo (graus) que o robô precisa girar para zerar o erro em X.
    // Usa só o X (descontado o alvo da tag) e uma distância de referência fixa.
    // Positivo = girar p/ esquerda (anti-horário). erroX > 0 = tag à direita do alvo.
    private double calcularErroShooter(double erroX) {
        return Math.toDegrees(Math.atan2(-erroX, DISTANCIA_REF_TAG)) + AJUSTE_FINO_GRAUS;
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

            double erro = calcularErroShooter(erroXMedio);
            telemetry.addData("Alinhamento", "tentativa %d | erro %.1f deg | erro X %.1f | X %.1f",
                    i + 1, erro, erroXMedio, tagX);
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
    // INTAKE E CATRACA
    // =====================================================================
    // Liga/desliga o intake completo (motor + servos), como no teleop
    private void ligarIntake(double potencia) {
        motorIt.setPower(potencia);
        servoitEsq.setPower(potencia);
        servoitDir.setPower(potencia);
    }

    private void abrirCatraca() {
        servoCatraca.setPosition(CATRACA_ABERTA);
        sleep(TEMPO_CATRACA_MS);
    }

    private void fecharCatraca() {
        servoCatraca.setPosition(CATRACA_FECHADA);
        sleep(TEMPO_CATRACA_MS);
    }

    // =====================================================================
    // SHOOTER
    // =====================================================================
    // Sobe a velocidade do shooter, abre a catraca e liga o intake para empurrar
    // os pólens até o shooter. Depois freia o shooter e fecha a catraca de novo.
    // Modo coleta: catraca fechada (pólens acumulam no intake) e shooter desligado
    private void modoColeta() {
        motorSh.setPower(0.0);
        servoCatraca.setPosition(CATRACA_FECHADA);
        sleep(TEMPO_CATRACA_MS);
    }
    private void lancarElementos() {
        telemetry.addData("Etapa", "Lançando elementos");
        telemetry.update();

        motorSh.setPower(POT_SHOOTER);
        timerShooter.reset();
        while (opModeIsActive() && timerShooter.milliseconds() < SHOOTER_SPINUP_MS) {
            idle();
        }

        abrirCatraca();
        ligarIntake(POT_INTAKE);
        sleep(TEMPO_ALIMENTACAO_MS);
        ligarIntake(0.0);

        motorSh.setPower(POT_SHOOTER_FREIO);
        sleep(SHOOTER_FREIO_MS);
        motorSh.setPower(0.0);

        fecharCatraca();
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
        ligarIntake(0.0);
        motorSh.setPower(0.0);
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