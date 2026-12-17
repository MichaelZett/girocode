# girocode

[![ci](https://github.com/MichaelZett/girocode/actions/workflows/ci.yml/badge.svg)](https://github.com/MichaelZett/girocode/actions/workflows/ci.yml)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=MichaelZett_girocode&metric=alert_status)](https://sonarcloud.io/project/overview?id=MichaelZett_girocode)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=MichaelZett_girocode&metric=coverage)](https://sonarcloud.io/component_measures?id=MichaelZett_girocode&metric=coverage)
[![Maven Central](https://img.shields.io/maven-central/v/de.zettsystems/girocode)](https://central.sonatype.com/artifact/de.zettsystems/girocode)

Payload for SEPA credit transfer QR codes following EPC069-12, known as *GiroCode* in Germany. Banking apps read such a
code and fill in the transfer. Java 17 or newer, no dependencies.

The library builds and validates the text inside the QR code. Drawing the code is left to a QR library such as ZXing.

## Usage

```groovy
implementation 'de.zettsystems:girocode:1.0.0'
```

```java
GiroCode giroCode = new GiroCode("Max Mustermann", "DE89 3704 0044 0532 0130 00", "", new BigDecimal("49.90"), "Invoice 123");

if (giroCode.problems().isEmpty()) {
    String payload = giroCode.payload();
}
```

`problems()` returns every violation as an enum constant, so an application can show its own texts in its own language.
`payload()` throws an `IllegalStateException` if there are any. Texts that are too long are reported, never cut.

## Drawing the QR code

- Use error correction level **M**, as EPC069-12 demands.
- Encode the payload as **UTF-8**. QR libraries often default to ISO-8859-1, which garbles umlauts in banking apps.

With ZXing:

```java
Map<EncodeHintType, Object> hints = Map.of(
        EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
        EncodeHintType.CHARACTER_SET, "UTF-8");
BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 300, 300, hints);
```

## Not supported

Purpose codes, structured remittance information (creditor reference, ISO 11649), transfers without an amount, and the
older version 001 of the format.

## Build

`./gradlew build` runs the tests, ErrorProne, NullAway, SpotBugs and the coverage limits. Another project on the same
machine uses the working copy with `./gradlew --include-build ../girocode build`.

## License

[Apache-2.0](LICENSE)
