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
public class Teste_Auto extends LinearOpMode {
    // CALIBRAÇÃO DO ALINHAMENTO COM A APRILTAG (SÓ EIXO X)
    // USE OS MESMOS VALORES CALIBRADOS NO TELEOP
    //                                          30   31   32   33   34   35   36   37
    private static final double[] TAG_X_ALVO = {0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0};
    private static final double DISTANCIA_REF_TAG = 40.0;
    // Trim final em graus (positivo = vira mais p/ esquerda).
    private static final double AJUSTE_FINO_GRAUS = 0.0;
    // Se o robô girar para o lado errado ao alinhar, troque para -1.0
    private static final double SINAL_GIRO_TAG = 1.0;
    private static final int AMOSTRAS_TAG = 5;
    // CORREÇÃO BRUSCA PELA CÂMERA (mesmos valores do teleop)
    private static final double TOLERANCIA_BRUSCA_GRAUS = 2.0;
    private static final double KP_GIRO = 0.05;      // potência por grau de erro
    private static final double POT_MIN_GIRO = 0.30; // nunca gira mais fraco que isso
    private static final double POT_MAX_GIRO = 0.80;
    // Ciclos seguidos dentro da tolerância para considerar alinhado
    private static final int CICLOS_ALINHADO = 3;
    // Tempo máximo tentando alinhar; depois lança do jeito que estiver
    private static final long TEMPO_MAX_ALINHAMENTO_MS = 3000;
    // CATRACA (porta entre o intake e o shooter)
    // Mesmas posições do teleop: dpad_down = aberta (0.0), dpad_up = fechada (0.37)
    private static final double CATRACA_ABERTA = 0.0;
    private static final double CATRACA_FECHADA = 0.37;
    // Tempo para o servo chegar na posição (ms)
    private static final long TEMPO_CATRACA_MS = 300;
    // Tempo para o intake levar os pólens para o shooter (durante o lançamento)
    private static final long TEMPO_ALIMENTACAO_MS = 1500;
    // BUSCA DA APRILTAG GIRANDO (etapa 4)
    private static final double PASSO_BUSCA_GRAUS = 12.0;
    private static final double LIMITE_BUSCA_GRAUS = 45.0;
    // Primeiro sentido da busca: 1.0 = esquerda, -1.0 = direita
    private static final double SENTIDO_BUSCA_INICIAL = 1.0;
    private static final long TEMPO_LEITURA_BUSCA_MS = 400;
    // Rota do robô
    // 1) Após 1º lançamento
    private static final double DISTANCIA_FRENTE_POS_LANC_1 = -15.0;
    private static final double GIRO_PEGAR_POLEN_GRAUS = -90.0;
    private static final double DISTANCIA_COLETA_POLENS_1 = 30.0;
    private static final double GIRO_ALINHAR_POS_POLEN_GRAUS = 70.0;
    private static final double DISTANCIA_FRENTE_ALINHADO = 20.0;
    private static final double DISTANCIA_FRENTE_POS_CURVA_DIREITA = -20.0;
    private static final double GIRO_CURVA_ESQUERDA_POS_ALINHADO = 13.0;
    // 2) Ré até o estacionamento
    private static final double DISTANCIA_RE_ESTACIONAMENTO_1 = 65.0;
    // 3) Diagonal para ler AprilTag e lançar
    private static final double GIRO_DIAGONAL_TAG_GRAUS = -135.0;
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
    // O autônomo só lança PÓLEN. A potência vem da tabela de pólen (PotenciaShooter),
    // pela distância da tag. POT_SHOOTER_POLEN só vale quando NÃO há leitura da tag.
    private static final double POT_SHOOTER_POLEN = -0.07;
    private static final double POT_SHOOTER_FREIO = -0.07;
    private static final long SHOOTER_SPINUP_MS = 1000;
    private static final long SHOOTER_FREIO_MS = 200;
    private static final double POT_INTAKE = 1.0;
    // Câmera e AprilTags
    private final AprilTagWebCam tagWebCam = new AprilTagWebCam();
    private boolean cameraAtiva = false;
    private int tagConfirmada = -1;
    private int ladoTravado = 0;          // 0 = livre, 1 = tags 30-33, 2 = tags 34-37
    private double tagX = 0.0;            // X bruto da última leitura (telemetria)
    private double erroXMedio = 0.0;      // erro em X já descontado o alvo de cada tag
    private boolean achouTagNaBusca = false;
    // Distância até a tag (ftcPose.range) e potência do shooter calculada a partir dela
    private double distanciaMedia = 0.0;
    private boolean temDistancia = false;
    private double potenciaShooterAtual = POT_SHOOTER_POLEN;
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
    // ROTA PRINCIPAL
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
                telemetry.addData("Distância / potência pólen", "%.1f / %.2f",
                        distanciaMedia, PotenciaShooter.calcularPolen(distanciaMedia));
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
            // 1. Alinha o SHOOTER com a AprilTag (correção brusca) e faz o 1º lançamento
            // ---------------------------------------------------------

            telemetry.addData("Etapa", "1 - Alinhando shooter pela AprilTag");
            telemetry.update();

            ligarIntake(POT_INTAKE);
            motorSh.setPower(POT_SHOOTER_POLEN);
            timerShooter.reset();
            servoCatraca.setPosition(CATRACA_FECHADA);
            ligarIntake(0.0);

            alinharBruscoComTag();
            imu.resetYaw();
            headingAlvoYaw = 0.0;

            // Potência do lançamento pela distância lida
            atualizarPotenciaPelaTag();

            pararCamera();
            lancarElementos();

            // 2. Frente, vira p/ pegar pólen, vira p/ alinhar, frente e curva esquerda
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

            // 3. Ré até o estacionamento
            telemetry.addData("Etapa", "3 - Indo de ré para o estacionamento");
            telemetry.update();

            andar(-Math.abs(DISTANCIA_RE_ESTACIONAMENTO_1));
            sleep(12);
            // 4. Gira na diagonal, PROCURA a tag girando, alinha o SHOOTER (correção brusca) e lança
            telemetry.addData("Etapa", "4 - Diagonal, procurando tag, alinhando e lançando");
            telemetry.update();

            double giroDiagonal = sentidoLado * GIRO_DIAGONAL_TAG_GRAUS;
            girarPorAngulo(giroDiagonal);
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroDiagonal);
            sleep(2);

            iniciarCamera();

            // A distância da etapa 1 era de outra posição: descarta e mede de novo aqui
            temDistancia = false;

            // 4a) Busca girando (volta à posição inicial se não achar)
            achouTagNaBusca = false;
            double giroBusca = procurarTagGirando();
            headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroBusca);

            // 4b) Se achou, alinha com a correção brusca (igual ao teleop)
            if (achouTagNaBusca) {
                double giroAlinhamento = alinharBruscoComTag();
                headingAlvoYaw = normalizarAngulo(headingAlvoYaw + giroAlinhamento);
            } else {
                telemetry.addData("Etapa 4", "Tag NAO encontrada na busca - lançando mesmo assim");
                telemetry.update();
            }

            // Potência do lançamento pela distância lida (sem leitura: POT_SHOOTER_POLEN)
            atualizarPotenciaPelaTag();
            pararCamera();

            ligarIntake(POT_INTAKE);
            sleep(2000);
            ligarIntake(0.0);
            sleep(1);
            servoCatraca.setPosition(CATRACA_ABERTA);
            lancarElementos();
            servoCatraca.setPosition(CATRACA_FECHADA);

            // 5. Se conserta, vai à flower, pega pólens e dá ré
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
            pararCamera();
            pararTudo();
            telemetry.addData("Status", "Rota concluída!");
            telemetry.update();
        }
    }
    // HARDWARE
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
    // CÂMERA E APRILTAGS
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
                distanciaMedia = d.ftcPose.range;
                temDistancia = true;
            }
            return true;
        }
        return false;
    }

    // Leitura fresca (média de várias amostras): X, erro em X e distância
    private boolean lerTagFresca(long timeoutMs) {
        if (!cameraAtiva) return false;

        double somaErroX = 0.0;
        double somaX = 0.0;
        double somaDist = 0.0;
        int n = 0;
        ElapsedTime t = new ElapsedTime();

        while (opModeIsActive() && t.milliseconds() < timeoutMs && n < AMOSTRAS_TAG) {
            tagWebCam.update();
            AprilTagSingleDetection d = tagWebCam.getFirstDetectedTag();
            if (d != null && d.ftcPose != null && tagValida(d.id)) {
                somaErroX += d.ftcPose.x - alvoXDaTag(d.id);
                somaX += d.ftcPose.x;
                somaDist += d.ftcPose.range;
                n++;
            }
            sleep(30);
        }

        if (n == 0) return false;

        erroXMedio = somaErroX / n;
        tagX = somaX / n;
        distanciaMedia = somaDist / n;
        temDistancia = true;
        return true;
    }

    // Procura a tag girando em passos: primeiro para um lado (até LIMITE_BUSCA_GRAUS),
    // depois para o outro (até 2 x LIMITE_BUSCA_GRAUS).
    // Achou: para de girar, marca achouTagNaBusca = true e retorna o giro feito.
    // Não achou: volta à posição inicial, achouTagNaBusca fica false e retorna 0.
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

    // CORREÇÃO BRUSCA (mesma do teleop)
    // A cada ciclo lê a tag, calcula o erro em graus e gira com potência proporcional,
    // nunca abaixo de POT_MIN_GIRO. Para quando fica CICLOS_ALINHADO ciclos seguidos
    // dentro da tolerância, ou quando estoura TEMPO_MAX_ALINHAMENTO_MS.
    // Sem ver a tag, o robô fica parado. Ao terminar, faz uma leitura com média para
    // atualizar a distância (potência do shooter). Retorna quanto girou (medido pelo IMU)
    // para o chamador atualizar o headingAlvoYaw.
    private double alinharBruscoComTag() {
        double anguloInicial = getAnguloAtual();
        ElapsedTime t = new ElapsedTime();
        int ciclosAlinhado = 0;

        while (opModeIsActive() && t.milliseconds() < TEMPO_MAX_ALINHAMENTO_MS) {
            tagWebCam.update();
            AprilTagSingleDetection d = tagWebCam.getFirstDetectedTag();

            if (d == null || d.ftcPose == null || !tagValida(d.id)) {
                pararTracao();
                ciclosAlinhado = 0;
                telemetry.addData("Alinhamento", "procurando a tag...");
                telemetry.update();
                idle();
                continue;
            }

            // Guarda a distância (a leitura com média, no fim, refina este valor)
            distanciaMedia = d.ftcPose.range;
            temDistancia = true;

            double erroX = d.ftcPose.x - alvoXDaTag(d.id);
            double erroGraus = SINAL_GIRO_TAG * calcularErroShooter(erroX);

            telemetry.addData("Alinhamento", "ID %d | X %.1f | erro X %.1f | erro %.1f graus",
                    d.id, d.ftcPose.x, erroX, erroGraus);
            telemetry.update();

            if (Math.abs(erroGraus) <= TOLERANCIA_BRUSCA_GRAUS) {
                pararTracao();
                ciclosAlinhado++;
                if (ciclosAlinhado >= CICLOS_ALINHADO) break;
                sleep(30); // espera um quadro novo da câmera
                continue;
            }
            ciclosAlinhado = 0;

            // Correção brusca: potência proporcional, mas nunca abaixo do mínimo
            double pot = Math.abs(erroGraus) * KP_GIRO;
            pot = Math.max(POT_MIN_GIRO, Math.min(POT_MAX_GIRO, pot));
            pot *= Math.signum(erroGraus); // erro positivo = girar para a esquerda

            motorDir.setPower(pot);
            motorEsq.setPower(-pot);
        }

        pararTracao();
        double giroFeito = normalizarAngulo(getAnguloAtual() - anguloInicial);

        // Robô parado: leitura com média para a distância usada na potência
        lerTagFresca(TEMPO_LEITURA_BUSCA_MS);

        return giroFeito;
    }

    // INTAKE E CATRACA
    // Os servos giram com o sinal OPOSTO ao do motor, como no teleop
    // (botão A: motor_it 1.0 e servos -1.0)
    private void ligarIntake(double potencia) {
        motorIt.setPower(potencia);
        servoitEsq.setPower(-potencia);
        servoitDir.setPower(-potencia);
    }

    private void abrirCatraca() {
        servoCatraca.setPosition(CATRACA_ABERTA);
        sleep(TEMPO_CATRACA_MS);
    }

    private void fecharCatraca() {
        servoCatraca.setPosition(CATRACA_FECHADA);
        sleep(TEMPO_CATRACA_MS);
    }

    // SHOOTER
    // Define a potência do próximo lançamento (pólen) pela distância da tag.
    // Sem leitura da tag, usa POT_SHOOTER_POLEN.
    private void atualizarPotenciaPelaTag() {
        if (temDistancia) {
            potenciaShooterAtual = PotenciaShooter.calcularPolen(distanciaMedia);
            telemetry.addData("Shooter", "distância %.1f -> potência %.2f",
                    distanciaMedia, potenciaShooterAtual);
        } else {
            potenciaShooterAtual = POT_SHOOTER_POLEN;
            telemetry.addData("Shooter", "sem leitura da tag -> potência padrão %.2f",
                    potenciaShooterAtual);
        }
        telemetry.update();
    }

    private void modoColeta() {
        motorSh.setPower(0.0);
        servoCatraca.setPosition(CATRACA_FECHADA);
        sleep(TEMPO_CATRACA_MS);
    }
    private void lancarElementos() {
        telemetry.addData("Etapa", "Lançando pólen | potência %.2f", potenciaShooterAtual);
        telemetry.update();

        motorSh.setPower(potenciaShooterAtual);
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

    // MOVIMENTOS BÁSICOS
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

    // UTILITÁRIOS
    private double getAnguloAtual() {
        return imu.getRobotYawPitchRollAngles().getYaw(AngleUnit.DEGREES);
    }

    private double normalizarAngulo(double angulo) {
        while (angulo > 180) angulo -= 360;
        while (angulo < -180) angulo += 360;
        return angulo;
    }
}