# Productos similares

[![CI](https://github.com/joelserranoperez/PruebaBack/actions/workflows/ci.yml/badge.svg)](https://github.com/joelserranoperez/PruebaBack/actions/workflows/ci.yml)

Solución a la prueba técnica de backend. Es una aplicación Spring Boot que expone en el puerto 5000 la operación `GET /product/{productId}/similar` del [contrato acordado](similarProducts.yaml): devuelve el detalle de los productos similares a uno dado, en el mismo orden de similitud, a partir de las [APIs que ya existen](existingApis.yaml).

El enunciado original está en [ENUNCIADO.md](ENUNCIADO.md).

## Requisitos

- Java 21. Maven no hace falta: el proyecto incluye el wrapper.
- Docker, para la imagen y para la prueba de carga.

## Cómo arrancarlo

Primero los mocks del enunciado y después la aplicación:

```bash
docker compose up -d simulado
./mvnw spring-boot:run
```

Y desde otra terminal:

```bash
curl http://localhost:5000/product/1/similar
```

Con Docker:

```bash
docker build -t similar-products .
docker run --rm -p 5000:5000 -e PRODUCT_API_BASE_URL=http://host.docker.internal:3001 similar-products
```

En Linux hay que añadir `--add-host host.docker.internal:host-gateway` al `docker run`.

## Tests

```bash
./mvnw verify
```

Hay tests unitarios del servicio y de la caché, tests del cliente HTTP contra WireMock y tests de la API completa, también con WireMock, para los casos de error y los productos lentos. El informe de cobertura de JaCoCo queda en `target/site/jacoco/index.html`.

La prueba de carga es la del enunciado:

```bash
docker compose up -d simulado influxdb grafana
docker compose run --rm k6 run scripts/test.js
```

Los resultados se ven en el [panel de Grafana](http://localhost:3000/d/Le2Ku9NMk/k6-performance-test).

## Diseño

El código se reparte en cuatro paquetes:

- `web`: el controlador y la traducción de errores a respuestas HTTP.
- `application`: el caso de uso y la interfaz `ProductCatalog`, que es todo lo que sabe de la API de productos.
- `infrastructure`: el cliente HTTP y la caché, las dos implementaciones de `ProductCatalog`.
- `domain`: el modelo y la excepción de producto no encontrado.

Para cada petición, el servicio:

1. Pide los ids similares. Si el producto no existe responde 404, y si la API de productos falla, 502.
2. Pide el detalle de todos los similares a la vez.
3. Espera como mucho `similar-products.timeout` (1 s por defecto).
4. Devuelve los que han llegado, en el orden original. Los que no existen, fallan o no llegan a tiempo se quedan fuera; los dos últimos casos dejan un aviso en el log.

He usado Spring MVC con hilos virtuales en lugar de WebFlux. El código se lee de arriba abajo, como uno bloqueante normal, y las esperas de red no ocupan hilos del sistema, así que aguanta muchas peticiones lentas a la vez.

### Resiliencia y rendimiento

- **Timeouts**: 1 s para conectar con la API de productos y 10 s para leer. El de lectura es solo una red de seguridad: lo que marca el tiempo de respuesta es el límite del servicio.
- **Caché**: las respuestas de la API se guardan un minuto en Caffeine, también los 404. Los errores no se guardan, para que un fallo puntual no dure un minuto.
- **Llamadas compartidas**: si llegan a la vez varias peticiones del mismo producto, solo sale una llamada a la API. Con los 200 usuarios virtuales del test, la API de productos recibe una petición por producto mientras dura la caché, no 200.
- **Productos lentos**: aunque la respuesta salga sin un producto lento, su llamada sigue en segundo plano hasta el timeout de lectura. Si llega, la siguiente petición ya lo encuentra en caché.

### Configuración

Cada propiedad se puede cambiar con una variable de entorno, por ejemplo `PRODUCT_API_BASE_URL` o `SIMILAR_PRODUCTS_TIMEOUT`.

| Propiedad | Por defecto | Qué controla |
|---|---|---|
| `product-api.base-url` | `http://localhost:3001` | URL de la API de productos |
| `product-api.connect-timeout` | `1s` | Tiempo máximo para conectar |
| `product-api.read-timeout` | `10s` | Tiempo máximo de lectura de cada llamada |
| `product-api.cache.ttl` | `1m` | Tiempo que se guarda cada respuesta |
| `product-api.cache.max-size` | `10000` | Número máximo de respuestas en caché |
| `similar-products.timeout` | `1s` | Tiempo máximo que espera el endpoint por los detalles |

### Limitaciones conocidas

- La llamada de ids similares solo está limitada por el timeout de lectura. Si esa API se queda colgada, la respuesta puede tardar hasta 10 s.
- Un producto que antes no existía puede tardar hasta un minuto en aparecer, porque el 404 está en caché.
- El producto que tarda 50 s nunca entra en caché: el timeout de lectura lo corta antes. En el escenario `verySlow` cada respuesta tarda alrededor de 1 s.
- Cada producto omitido deja un aviso en el log. Con mucha carga puede ser ruido.
- No hay circuit breaker. Si la API de productos se degrada, cada petición la sigue llamando y esperando sus timeouts. Es la siguiente mejora que haría.

## CI/CD

El workflow [`ci.yml`](.github/workflows/ci.yml) se ejecuta en cada pull request y en cada push a `main`. Tiene tres jobs encadenados, y cada uno solo arranca si el anterior ha terminado bien:

1. **Build and test**: compila, pasa los tests y publica el resumen de cobertura. Los informes de tests y de JaCoCo quedan como artefactos.
2. **Load test (k6)**: construye la imagen, la arranca con los mocks del enunciado, hace una petición de prueba y lanza el test de k6.
3. **Publish image**: solo en `main`. Sube la imagen a GitHub Container Registry como `ghcr.io/joelserranoperez/pruebaback`, con las etiquetas `latest` y el hash corto del commit.
