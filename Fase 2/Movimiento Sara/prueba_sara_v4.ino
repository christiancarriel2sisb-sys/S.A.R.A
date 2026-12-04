#include <Servo.h>

// Mapeo físico de pines (HC-SR04, Puente H L298N y microservo)
#define TRIG_PIN 10
#define ECHO_PIN 12
#define enA 11
#define in1 9
#define in2 8
#define in3 7
#define in4 6
#define enB 5
#define servoPin 3

// Parámetros de calibración: VELOCIDAD MEDIA (150 de 255) y freno a 15 cm
int distanciaSeguridadCm = 15;
int limiteTraccionPwm = 150;
const int TIEMPO_GIRO_ESQUIVE = 200;
const int TIEMPO_RETROCESO = 220;

// Corte de seguridad por batería crítica (CU-17)
int porcentajeBateria = 100;
bool corteBateriaBaja = false;

// Supervisión de fallas de hardware (CU-21)
int lecturasInvalidasSensor = 0;
bool fallaSensorUltrasonico = false;
unsigned long ultimoLatidoSerialMs = 0;
// Subimos a 15 segundos para que la orden '1' de la app alcance a ejecutarse sin cortarse sola
const unsigned long TIMEOUT_BUS_SERIE_MS = 15000;
bool fallaBusSerieReportada = false;

char estadoActual = '6';
unsigned long ultimaMedicionMs = 0;
int lecturasObstaculoConsecutivas = 0;

class Motor {
    int enablePin;
    int directionPin1;
    int directionPin2;

  public:
    Motor(int ENPin, int dPin1, int dPin2) {
      enablePin = ENPin;
      directionPin1 = dPin1;
      directionPin2 = dPin2;
    }

    void init() {
      pinMode(enablePin, OUTPUT);
      pinMode(directionPin1, OUTPUT);
      pinMode(directionPin2, OUTPUT);
      stop();
    }

    void aplicarTraccionCalibrada() {
      if (enablePin == 9 || enablePin == 10) {
        digitalWrite(enablePin, (limiteTraccionPwm > 0) ? HIGH : LOW);
      } else {
        analogWrite(enablePin, limiteTraccionPwm);
      }
    }

    void forward() {
      if (corteBateriaBaja) {
        stop();
        return;
      }
      digitalWrite(directionPin1, LOW);
      digitalWrite(directionPin2, HIGH);
      aplicarTraccionCalibrada();
    }

    void backward() {
      if (corteBateriaBaja) {
        stop();
        return;
      }
      digitalWrite(directionPin1, HIGH);
      digitalWrite(directionPin2, LOW);
      aplicarTraccionCalibrada();
    }

    void stop() {
      digitalWrite(directionPin1, LOW);
      digitalWrite(directionPin2, LOW);
      digitalWrite(enablePin, LOW);
    }
};

Motor leftMotor = Motor(enA, in1, in2);
Motor rightMotor = Motor(enB, in3, in4);
Servo myservo;

void moverServo(int angulo) {
  myservo.attach(servoPin);
  myservo.write(angulo);
  delay(250);
  myservo.detach();
}

void setup() {
  Serial.begin(115200);
  Serial.setTimeout(15);

  pinMode(TRIG_PIN, OUTPUT);
  digitalWrite(TRIG_PIN, LOW);
  pinMode(ECHO_PIN, INPUT);

  moverServo(90);

  leftMotor.init();
  rightMotor.init();

  ultimoLatidoSerialMs = millis();
  Serial.println("SYS:SARA_READY");
}

long leerVoltajePlacaMv() {
  ADMUX = _BV(REFS0) | _BV(MUX3) | _BV(MUX2) | _BV(MUX1);
  delay(2);
  ADCSRA |= _BV(ADSC);
  while (bit_is_set(ADCSRA, ADSC));
  long adc = ADCL;
  adc |= ADCH << 8;
  if (adc == 0) return 5000;
  return 1125300L / adc;
}

long medirDistanciaCm() {
  digitalWrite(TRIG_PIN, LOW);
  delayMicroseconds(2);
  digitalWrite(TRIG_PIN, HIGH);
  delayMicroseconds(10);
  digitalWrite(TRIG_PIN, LOW);

  unsigned long tInicio = micros();
  long duracion = pulseIn(ECHO_PIN, HIGH, 15000);
  unsigned long tTranscurrido = micros() - tInicio;

  if (duracion == 0 && tTranscurrido < 500) {
    lecturasInvalidasSensor++;
    if (lecturasInvalidasSensor >= 5 && !fallaSensorUltrasonico) {
      fallaSensorUltrasonico = true;
      Serial.println("ERR:CU21_FALLA_SENSOR_PROXIMIDAD");
    }
    return 999;
  }

  lecturasInvalidasSensor = 0;
  fallaSensorUltrasonico = false;

  if (duracion == 0) return 999;
  return duracion / 58;
}

void esquivarObstaculoInferior() {
  leftMotor.stop();
  rightMotor.stop();
  delay(150);

  myservo.attach(servoPin);
  myservo.write(140);
  delay(300);
  long distIzq = medirDistanciaCm();
  Serial.print("CAL_IZQ_CM=");
  Serial.println(distIzq);

  myservo.write(40);
  delay(350);
  long distDer = medirDistanciaCm();
  Serial.print("CAL_DER_CM=");
  Serial.println(distDer);

  myservo.write(90);
  delay(150);
  myservo.detach();

  if (Serial.available() > 0 && Serial.peek() == '6') {
    return;
  }

  if (corteBateriaBaja) {
    leftMotor.stop();
    rightMotor.stop();
    return;
  }

  leftMotor.backward();
  rightMotor.backward();
  delay(TIEMPO_RETROCESO);

  if (distIzq >= distDer) {
    leftMotor.backward();
    rightMotor.forward();
    delay(TIEMPO_GIRO_ESQUIVE);
  } else {
    leftMotor.forward();
    rightMotor.backward();
    delay(TIEMPO_GIRO_ESQUIVE);
  }

  if ((estadoActual == '1' || estadoActual == '0') && !corteBateriaBaja) {
    leftMotor.forward();
    rightMotor.forward();
  } else {
    leftMotor.stop();
    rightMotor.stop();
  }
}

void procesarComandoHardware(char tipo) {
  unsigned long tEspera = millis();
  while (Serial.available() == 0 && (millis() - tEspera < 15)) {
  }
  if (Serial.available() == 0) return;
  int nextChar = Serial.peek();
  if (nextChar != '-' && (nextChar < '0' || nextChar > '9')) return;

  int valor = Serial.parseInt();

  if (tipo == 'D') {
    distanciaSeguridadCm = constrain(valor, 10, 100);
    Serial.print("ACK:CU23_DIST_CM=");
    Serial.println(distanciaSeguridadCm);
  }
  else if (tipo == 'T') {
    limiteTraccionPwm = constrain(valor, 0, 255);
    Serial.print("ACK:CU23_TRAC_PWM=");
    Serial.println(limiteTraccionPwm);
  }
  else if (tipo == 'B') {
    porcentajeBateria = constrain(valor, 0, 100);
    if (porcentajeBateria <= 10) {
      corteBateriaBaja = true;
      estadoActual = '6';
      leftMotor.stop();
      rightMotor.stop();
      Serial.print("ERR:CU17_CORTE_MOTORES_BAT=");
      Serial.print(porcentajeBateria);
      Serial.print("%,MV=");
      Serial.println(leerVoltajePlacaMv());
    } else {
      corteBateriaBaja = false;
    }
  }
}

void loop() {
  if (Serial.available() > 0) {
    char comando = Serial.read();

    ultimoLatidoSerialMs = millis();
    fallaBusSerieReportada = false;

    if (comando != '\n' && comando != '\r' && comando != ' ') {
      switch (comando) {
        case '0': // Autónomo
        case '1': // Avanzar
          if (corteBateriaBaja) {
            leftMotor.stop();
            rightMotor.stop();
            Serial.println("ERR:CU17_BLOQUEO_BATERIA_ACTIVO");
          } else {
            bool cambio = (estadoActual != comando);
            if (cambio) {
              lecturasObstaculoConsecutivas = 0;
            }
            estadoActual = comando;
            leftMotor.forward();
            rightMotor.forward();
            if (cambio) {
              Serial.print("ACK:MOV=");
              Serial.print(comando);
              Serial.print(",PWM=");
              Serial.print(limiteTraccionPwm);
              Serial.print(",DIST=");
              Serial.println(distanciaSeguridadCm);
            }
          }
          break;

        case '2': // Giro izquierda (más suave a velocidad media)
          if (!corteBateriaBaja) {
            bool cambio = (estadoActual != '2');
            estadoActual = '2';
            leftMotor.backward();
            rightMotor.forward();
            if (cambio) Serial.println("ACK:MOV=2");
          }
          break;

        case '3': // Giro derecha (más suave a velocidad media)
          if (!corteBateriaBaja) {
            bool cambio = (estadoActual != '3');
            estadoActual = '3';
            leftMotor.forward();
            rightMotor.backward();
            if (cambio) Serial.println("ACK:MOV=3");
          }
          break;

        case '4': // Calibración y esquive
          esquivarObstaculoInferior();
          ultimoLatidoSerialMs = millis();
          break;

        case '5': // Retroceder
          if (!corteBateriaBaja) {
            bool cambio = (estadoActual != '5');
            estadoActual = '5';
            leftMotor.backward();
            rightMotor.backward();
            if (cambio) Serial.println("ACK:MOV=5");
          }
          break;

        case '6': // Parada de emergencia
          {
            bool cambio = (estadoActual != '6');
            estadoActual = '6';
            lecturasObstaculoConsecutivas = 0;
            leftMotor.stop();
            rightMotor.stop();
            if (cambio) Serial.println("ACK:MOV=6");
          }
          break;

        case '7': // Servo izquierda (140°)
          moverServo(140);
          break;

        case '8': // Servo derecha (40°)
          moverServo(40);
          break;

        case '9': // Servo centro (90°)
          moverServo(90);
          break;

        case 'D':
        case 'T':
        case 'B':
          procesarComandoHardware(comando);
          break;
      }
    }
  }

  // Parada de seguridad si pasa 15 s sin recibir señal USB
  if (estadoActual != '6' && (millis() - ultimoLatidoSerialMs > TIMEOUT_BUS_SERIE_MS)) {
    estadoActual = '6';
    leftMotor.stop();
    rightMotor.stop();
    if (!fallaBusSerieReportada) {
      fallaBusSerieReportada = true;
      Serial.println("ERR:CU21_DESCONEXION_BUS_SERIE_ACTUADORES");
    }
  }

  // Freno anticolisión cada 50 ms mientras avanza
  if ((estadoActual == '1' || estadoActual == '0') && !corteBateriaBaja && (millis() - ultimaMedicionMs >= 50)) {
    ultimaMedicionMs = millis();
    long cm = medirDistanciaCm();

    if (cm > 0 && cm <= distanciaSeguridadCm) {
      lecturasObstaculoConsecutivas++;
      if (lecturasObstaculoConsecutivas >= 2) {
        estadoActual = '6';
        lecturasObstaculoConsecutivas = 0;
        leftMotor.stop();
        rightMotor.stop();
        Serial.print("ACK:OBS_FRENO_CM=");
        Serial.println(cm);
      }
    } else {
      lecturasObstaculoConsecutivas = 0;
    }
  }
}