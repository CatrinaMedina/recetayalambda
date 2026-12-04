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

Despliegue AWS e integración SQS-Lambda comprobados. DLQ configurada y cifrada; traslado de mensajes fallidos no probado.

El Jenkinsfile actual contiene una estructura inicial de ejemplo y no constituye un pipeline CI/CD completo.

Verificacion AWS
La funcion recetaya-reserva fue desplegada en AWS Lambda con Java 17,
512 MB de memoria y un desencadenador Amazon SQS.

CloudWatch registro la reserva exitosa de la receta 1,
con una duracion de ejecucion de 878.38 ms.

La carpeta api-proxy contiene la funcion Python intermediaria entre
Amazon API Gateway y Spring Gateway mediante conectividad privada.

Esta alternativa se implemento debido a las restricciones IAM
del laboratorio para crear recursos de AWS Cloud Map.

La integracion SQS-Lambda fue comprobada con datos reales de prueba.
Las pruebas de DLQ, apertura del Circuit Breaker y CI/CD
no se consideran verificadas.

## Configuracion del entorno desplegado

- Funcion: recetaya-reserva.
- Region: us-east-1.
- Runtime: Java 17.
- Memoria: 512 MB.
- Timeout: 60 segundos.
- Handler: com.java.lambda.ReservaHandler::handleRequest.
- INVENTARIO_URL: http://172.31.8.30:8083
- RECETAS_URL: http://172.31.8.30:8082
- Conectividad privada mediante VPC y grupos de seguridad.
- Desencadenador: cola recetaya-reservas.

## Despliegue y actualizacion

Compilar con Maven y Java 17:

    mvn clean package

El plugin Maven Shade genera el JAR con sus dependencias.

Para actualizar la funcion existente desde un entorno
con AWS CLI y credenciales vigentes:

    aws lambda update-function-code --function-name recetaya-reserva --zip-file fileb://target/lambda-reserva-1.0.0.jar --region us-east-1

    aws lambda wait function-updated --function-name recetaya-reserva --region us-east-1

La funcion requiere un rol IAM autorizado, acceso a SQS,
CloudWatch y conectividad con los microservicios privados.

## Configuracion de mensajeria y resiliencia

- Cola principal: recetaya-reservas.
- Dead Letter Queue: recetaya-reservas-dlq.
- Limite de recepciones: 5.
- Tiempo de visibilidad: 360 segundos.
- Retencion DLQ: 14 dias.
- Cifrado SSE-SQS habilitado en ambas colas.

Circuit Breaker mediante Resilience4j:

- Umbral de fallos: 50%.
- Ventana: 3 llamadas.
- Minimo: 3 llamadas.
- Estado abierto: 30 segundos.
- Estado semiabierto: 1 llamada permitida.

## Prueba de integracion

Crear una receta valida mediante la API autenticada.
Recetas publica el mensaje en SQS y Lambda procesa
la reserva, actualizando su estado a RESERVADA.

Consultar los registros de ejecucion:

    aws logs tail /aws/lambda/recetaya-reserva --since 10m --format short --region us-east-1

## Resultados comprobados

El 3 de diciembre de 2026 se verifico la reserva
exitosa de la receta 2 mediante SQS y Lambda.

- Duracion: 1607.82 ms.
- Memoria utilizada: 128 MB de 512 MB.
- Estado posterior a la reserva: RESERVADA.
- Estado posterior a la dispensacion: DISPENSADA.

La configuracion de DLQ y su cifrado fueron comprobados.
La apertura del Circuit Breaker y el traslado efectivo
de mensajes fallidos a la DLQ no fueron probados.


## Creacion inicial de la funcion Lambda

Compilar el proyecto con Java 17:

    mvn clean package

Configurar las siguientes variables con los recursos autorizados
del entorno AWS:

- LAMBDA_ROLE_ARN: ARN del rol de ejecucion.
- SUBNET_IDS: identificadores de subredes separados por comas.
- SECURITY_GROUP_IDS: identificadores de grupos de seguridad.
- QUEUE_ARN: ARN de la cola recetaya-reservas.

Crear la funcion, si todavia no existe:

    aws lambda create-function \
      --function-name recetaya-reserva \
      --runtime java17 \
      --handler com.java.lambda.ReservaHandler::handleRequest \
      --role "$LAMBDA_ROLE_ARN" \
      --zip-file fileb://target/lambda-reserva-1.0.0.jar \
      --memory-size 512 \
      --timeout 60 \
      --vpc-config "SubnetIds=$SUBNET_IDS,SecurityGroupIds=$SECURITY_GROUP_IDS" \
      --environment 'Variables={INVENTARIO_URL=http://172.31.8.30:8083,RECETAS_URL=http://172.31.8.30:8082}' \
      --region us-east-1

El rol requiere permisos para consumir mensajes SQS,
registrar eventos en CloudWatch y establecer conectividad VPC.

## Asociacion del trigger SQS

Una vez que la funcion este activa, crear la asociacion
si no existe previamente:

    aws lambda create-event-source-mapping \
      --function-name recetaya-reserva \
      --event-source-arn "$QUEUE_ARN" \
      --batch-size 1 \
      --enabled \
      --region us-east-1

Verificar la asociacion:

    aws lambda list-event-source-mappings \
      --function-name recetaya-reserva \
      --region us-east-1

La prueba funcional consiste en crear una receta autenticada,
comprobar su estado RESERVADA y consultar los registros
de ejecucion en CloudWatch.

Estas instrucciones describen la instalacion inicial.
No es necesario recrear la funcion ni el trigger existentes.
