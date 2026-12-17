# Presentación de las exportaciones

Identidad de TaskTracker: azul atlántico `#0369a1`, tinta `#0c2e42` y hielo `#f0f9ff`. `ExcelReportStyle` comparte encabezados, filas alternadas, formato de impresión A4, fechas, numeración y colores semánticos en las exportaciones de horas extras y de equipo. Se reutiliza Apache POI; no se agregan dependencias.

## Horas extras

Se conservan los nombres de hojas, el orden de columnas y los encabezados en la primera fila para permitir su reimportación. Horas extras incorpora fechas Excel y horas con dos decimales; mantiene el total al final y todos los registros que se descargaban anteriormente.

## Verificación

Java 21: `mvn -Dtest=OvertimeExcelApiTest,OvertimeApiTest test`. Las pruebas cubren tipos de datos, autenticación, CSRF y los contratos de importación existentes.
