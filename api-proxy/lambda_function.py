import base64
import http.client
import json
import re

def lambda_handler(event, context):
    method = event["requestContext"]["http"]["method"]
    path = event["rawPath"]
    query = event.get("rawQueryString", "")

    if not re.fullmatch(
        r"/(usuarios|roles|recetas|inventario|medicamentos|sucursales|dispensaciones)(/[A-Za-z0-9_-]+)*/?",
        path
    ):
        return {
            "statusCode": 404,
            "body": json.dumps({"error": "Ruta no permitida"})
        }

    if query:
        path += "?" + query

    headers = {
        key: value
        for key, value in event.get("headers", {}).items()
        if key.lower() in ("authorization", "content-type", "accept")
    }

    body = event.get("body")

    if body is not None:
        body = base64.b64decode(body) if event.get("isBase64Encoded") else body.encode("utf-8")

    connection = http.client.HTTPConnection(
        "172.31.8.30", 8080, timeout=20
    )

    try:
        connection.request(method, path, body=body, headers=headers)
        response = connection.getresponse()

        return {
            "statusCode": response.status,
            "headers": {
                "content-type": response.getheader(
                    "Content-Type", "application/json"
                )
            },
            "body": response.read().decode("utf-8"),
            "isBase64Encoded": False
        }

    except (OSError, http.client.HTTPException):
        return {
            "statusCode": 502,
            "body": json.dumps({"error": "Gateway no disponible"})
        }

    finally:
        connection.close()