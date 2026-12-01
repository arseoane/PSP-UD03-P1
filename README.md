# Calculadora cliente-servidor

Calculadora multiusuario implementada con sockets TCP y un protocolo propio de
texto, una línea por solicitud. La aritmética se ejecuta únicamente en el
servidor. Cada conexión conserva su último resultado y todas las conexiones
comparten un historial limitado a las 100 operaciones más recientes.

## Compilar y ejecutar

Se necesita Java 8 o posterior. Desde la raíz del proyecto:

```bash
mkdir -p out
javac -encoding UTF-8 -d out src/*.java
java -cp out CalculatorServer [puerto]
java -cp out CalculatorClient [host] [puerto]
```

El puerto predeterminado es `5000` y el host predeterminado del cliente es
`localhost`. Ejecuta el servidor en un equipo y tantos clientes como necesites;
para conectar clientes desde otros equipos, usa como host la dirección del
servidor y permite el puerto TCP elegido en la red.

## Protocolo

El cliente se identifica al conectarse con `HELLO <puesto>`. El nombre admite
letras, números, punto, guion y guion bajo (hasta 40 caracteres). Cada solicitud
y respuesta ocupa una línea UTF-8 terminada en salto de línea:

| Solicitud | Respuesta / comportamiento |
| --- | --- |
| `ADD <a> <b>` | Suma en el servidor |
| `SUB <a> <b>` | Resta en el servidor |
| `MUL <a> <b>` | Multiplicación en el servidor |
| `DIV <a> <b>` | División en el servidor, con precisión decimal de 34 dígitos |
| `LAST` | Devuelve el resultado más reciente de esta conexión |
| `HISTORY [n]` | Muestra hasta `n` operaciones compartidas (por defecto 10; máximo 100) |
| `HELP` | Lista los comandos |
| `QUIT` | Responde `OK BYE` y cierra esta conexión |

Los operandos son números decimales o `LAST`, que se sustituye por el resultado
anterior de esa misma sesión. Las respuestas simples empiezan por `OK` o `ERR`.
El historial usa `OK HISTORY <cantidad>`, una línea `HIST ...` por operación y
`END` como terminador. Así, el cliente puede leer la respuesta completa sin
confundirla con la siguiente. Los errores de sintaxis o cálculo se informan sin
cerrar la conexión. Un cierre inesperado de un cliente no afecta a los demás.

## Uso de inteligencia artificial

Se utilizó GitHub Copilot para ayudar a diseñar el protocolo, redactar la
implementación inicial del cliente y del servidor, y preparar esta documentación.
El código y el protocolo se revisaron y ajustaron para incluir sesiones
independientes, historial compartido sincronizado, validación de entradas,
respuestas de error y manejo de desconexiones. La persona autora debe poder
explicar y defender estas decisiones y el funcionamiento del código.
