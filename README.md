# RecetaYa - Lambda de Reserva

Función Java 17 destinada al procesamiento asíncrono de solicitudes de reserva mediante Amazon SQS.

## Funcionamiento

1. Recibe el evento SQS.
2. Consulta el estado de la receta.
3. Solicita la reserva al microservicio Inventario.
4. Actualiza la receta al estado RESERVADA.

## Resiliencia

Utiliza Resilience4j Circuit Breaker para proteger la comunicación con Inventario.

Los errores de procesamiento generan excepciones para permitir los reintentos gestionados mediante la integración SQS-Lambda.

## Configuración AWS

- Runtime: Java 17.
- Handler: com.java.lambda.ReservaHandler::handleRequest.
- INVENTARIO_URL: dirección accesible del servicio Inventario.
- RECETAS_URL: dirección accesible del servicio Recetas.

## Compilación

```bash
bash mvnw clean package
```

Artefacto generado:

target/lambda-reserva-1.0.0.jar

## Archivos de prueba

- test-sqs.json
- test-lambda-directo.json

Los identificadores y cantidades deben corresponder a datos existentes.

## Estado

Código implementado y compilado.

Despliegue en AWS, configuración SQS, DLQ y pruebas reales de Lambda pendientes.

El Jenkinsfile actual contiene una estructura inicial de ejemplo y no constituye un pipeline CI/CD completo.
