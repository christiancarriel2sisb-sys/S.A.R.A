#include <Servo.h>

const int PIN_ENA = 5;       // PWM Motor A (L298N)
const int PIN_IN1 = 7;       // Dirección Motor A
const int PIN_IN2 = 8;       // Dirección Motor A
const int PIN_ENB = 6;       // PWM Motor B (L298N)
const int PIN_IN3 = 9;       // Dirección Motor B
const int PIN_IN4 = 10;      // Dirección Motor B

const int PIN_TRIG = 11;     // HC-SR04 TRIG
const int PIN_ECHO = 12;     // HC-SR04 ECHO
const int PIN_SERVO = 3;     // Servo del cuello / sensor

Servo neckServo;

// Parámetros sincronizados desde Android vía SerialDispatcher (115200 bps / 10 Hz)
int safetyDistCm = 20;       // Trama D<cm>
int maxTractionPwm = 220;    // Trama T<pwm> (0..255)
int batteryPercent = 100;    // Trama B<pct>

char currentMotionCmd = '6'; // '1' avanzar, '2' izq, '3' der, '6' detener
bool obstacleBlocked = false;
unsigned long lastSerialMs = 0;
const unsigned long WATCHDOG_TIMEOUT_MS = 3000;

String serialLineBuffer = "";

void detenerMotores() {
  analogWrite(PIN_ENA, 0);
  analogWrite(PIN_ENB, 0);
  digitalWrite(PIN_IN1, LOW);
  digitalWrite(PIN_IN2, LOW);
  digitalWrite(PIN_IN3, LOW);
  digitalWrite(PIN_IN4, LOW);
}

void avanzar() {
  if (obstacleBlocked || batteryPercent <= 10) {
    detenerMotores();
    return;
  }
  digitalWrite(PIN_IN1, HIGH);
  digitalWrite(PIN_IN2, LOW);
  digitalWrite(PIN_IN3, HIGH);
  digitalWrite(PIN_IN4, LOW);
  analogWrite(PIN_ENA, maxTractionPwm);
  analogWrite(PIN_ENB, maxTractionPwm);
}

void girarIzquierda() {
  if (batteryPercent <= 10) {
    detenerMotores();
    return;
  }
  int turnPwm = min(maxTractionPwm, 190);
  digitalWrite(PIN_IN1, LOW);
  digitalWrite(PIN_IN2, HIGH);
  digitalWrite(PIN_IN3, HIGH);
  digitalWrite(PIN_IN4, LOW);
  analogWrite(PIN_ENA, turnPwm);
  analogWrite(PIN_ENB, turnPwm);
}

void girarDerecha() {
  if (batteryPercent <= 10) {
    detenerMotores();
    return;
  }
  int turnPwm = min(maxTractionPwm, 190);
  digitalWrite(PIN_IN1, HIGH);
  digitalWrite(PIN_IN2, LOW);
  digitalWrite(PIN_IN3, LOW);
  digitalWrite(PIN_IN4, HIGH);
  analogWrite(PIN_ENA, turnPwm);
  analogWrite(PIN_ENB, turnPwm);
}

long leerDistanciaCm() {
  digitalWrite(PIN_TRIG, LOW);
  delayMicroseconds(2);
  digitalWrite(PIN_TRIG, HIGH);
  delayMicroseconds(10);
  digitalWrite(PIN_TRIG, LOW);

  long durationUs = pulseIn(PIN_ECHO, HIGH, 25000);
  if (durationUs <= 0) return -1;
  return durationUs / 58;
}

void aplicarComando(const String& raw) {
  String cmd = raw;
  cmd.trim();
  if (cmd.length() == 0) return;

  lastSerialMs = millis();

  // Trama de calibración de distancia segura: D20
  if (cmd.startsWith("D")) {
    int val = cmd.substring(1).toInt();
    if (val >= 10 && val <= 100) {
      safetyDistCm = val;
      Serial.print("ACK:CAL_DIST=");
      Serial.println(safetyDistCm);
    }
    return;
  }

  // Trama de límite de tracción PWM: T255
  if (cmd.startsWith("T")) {
    int val = cmd.substring(1).toInt();
    if (val >= 0 && val <= 255) {
      maxTractionPwm = val;
      Serial.print("ACK:CAL_PWM=");
      Serial.println(maxTractionPwm);
    }
    return;
  }

  // Trama de estado de batería desde Android: B100 / B10
  if (cmd.startsWith("B")) {
    batteryPercent = cmd.substring(1).toInt();
    if (batteryPercent <= 10) {
      currentMotionCmd = '6';
      detenerMotores();
    }
    Serial.print("ACK:BAT=");
    Serial.println(batteryPercent);
    return;
  }

  // Comandos de movimiento: '1' avanzar, '2' izquierda, '3' derecha, '6' detener
  char c = cmd.charAt(0);
  if (c == '1' || c == '2' || c == '3' || c == '6') {
    currentMotionCmd = c;
    if (c == '6') {
      obstacleBlocked = false;
      detenerMotores();
      Serial.println("ACK:STOP");
    } else if (c == '1') {
      if (!obstacleBlocked) {
        avanzar();
        Serial.println("ACK:FWD");
      }
    } else if (c == '2') {
      girarIzquierda();
      Serial.println("ACK:LEFT");
    } else if (c == '3') {
      girarDerecha();
      Serial.println("ACK:RIGHT");
    }
  }
}

void setup() {
  Serial.begin(115200);

  pinMode(PIN_ENA, OUTPUT);
  pinMode(PIN_IN1, OUTPUT);
  pinMode(PIN_IN2, OUTPUT);
  pinMode(PIN_ENB, OUTPUT);
  pinMode(PIN_IN3, OUTPUT);
  pinMode(PIN_IN4, OUTPUT);

  pinMode(PIN_TRIG, OUTPUT);
  pinMode(PIN_ECHO, INPUT);

  neckServo.attach(PIN_SERVO);
  neckServo.write(90);

  detenerMotores();
  lastSerialMs = millis();
  Serial.println("ACK:BOOT_READY");
}

void loop() {
  // 1. Leer tramas entrantes desde Android por USB-OTG
  while (Serial.available() > 0) {
    char ch = (char)Serial.read();
    if (ch == '\n') {
      aplicarComando(serialLineBuffer);
      serialLineBuffer = "";
    } else if (ch != '\r') {
      serialLineBuffer += ch;
    }
  }

  // 2. Watchdog de enlace USB (3000 ms sin comandos válidos -> detener motores)
  if (millis() - lastSerialMs > WATCHDOG_TIMEOUT_MS) {
    currentMotionCmd = '6';
    detenerMotores();
  }

  // 3. Monitoreo ultrasónico al avanzar ('1')
  long distCm = leerDistanciaCm();
  if (distCm > 0 && distCm <= safetyDistCm) {
    if (currentMotionCmd == '1' && !obstacleBlocked) {
      obstacleBlocked = true;
      currentMotionCmd = '6';
      detenerMotores();
      // Notifica a SerialDispatcher para forzar latestCommand = "6\n"
      Serial.print("ACK:OBS_FRENO_CM=");
      Serial.println(distCm);
    }
  } else if (distCm > safetyDistCm + 5) {
    // Libera el bloqueo de obstáculo solo cuando hay margen seguro
    obstacleBlocked = false;
  }

  delay(30);
}