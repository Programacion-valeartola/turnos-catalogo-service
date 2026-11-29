# turnos-catalogo-service

Servicio de catálogo y sincronización del proyecto integrador 2026 de Programación II. Mantiene una réplica local del catálogo de la cátedra (categorías, profesionales y horarios semanales) mediante snapshot, Redis y Kafka, y resuelve la búsqueda de profesionales utilizando exclusivamente datos locales.

## Arquitectura

La solución está compuesta por una aplicación Android desarrollada con Kotlin Multiplatform y dos servicios backend independientes en Java y Spring Boot, cada uno con su propia base de datos PostgreSQL. Ambos servicios se integran con el servicio central de la cátedra mediante REST, Redis y Kafka.

```mermaid
flowchart LR
    KMP["App Android<br/>(Kotlin Multiplatform)"]

    subgraph PROPIOS["Servicios propios · Docker Compose"]
        TURDB[("PostgreSQL<br/>turnos-db :5434")]
        TUR["Servicio de turnos<br/>y reservas · :8082"]
        CAT["Servicio de catálogo<br/>y sincronización · :8081"]
        CATDB[("PostgreSQL<br/>catalogo-db :5433")]
    end

    subgraph CATEDRA["Servicio de la cátedra · red ZeroTier"]
        KAFKA{{"Kafka :9094"}}
        API["API REST :8090"]
        REDIS[("Redis :6379")]
    end

    KMP -- "registro, login,<br/>turnos y reservas" --> TUR
    KMP -- "búsqueda de<br/>profesionales" --> CAT
    TUR -- "profesional y<br/>horarios vigentes" --> CAT
    TUR --- TURDB
    CAT --- CATDB

    TUR <-- "teléfono y resultados" --> KAFKA
    TUR -- "holds, reservas,<br/>ocupaciones" --> API
    CAT -- "snapshot" --> API
    CAT -- "cambios" --> REDIS
    KAFKA -- "CatalogUpdated" --> CAT
```

| Componente | Responsabilidad |
|---|---|
| App Android (KMP) | Registro, inicio de sesión, búsqueda de profesionales y gestión de reservas propias |
| Servicio de catálogo | Copia local del catálogo, sincronización completa e incremental y búsqueda de profesionales |
| Servicio de turnos | Usuarios y JWT, disponibilidad, proceso de reserva, consulta y cancelación |
| Servicio de la cátedra | Fuente autoritativa del catálogo, holds y reservas |

Cada servicio es propietario exclusivo de su base de datos y administra sus propias migraciones. La comunicación entre los servicios propios y desde la aplicación se protege con JWT; el acceso al servicio de la cátedra utiliza el JWT técnico del proyecto, que nunca se expone a la aplicación.

## Tecnologías

- Java 21 y Spring Boot
- PostgreSQL 17 (Docker Compose)
- Flyway para migraciones de base de datos
- Arquitectura hexagonal (puertos y adaptadores)
- Redis y Kafka (integración con la cátedra)
- Spring Security con JWT (resource server)

## Requisitos

- JDK 21
- Docker Desktop
- Acceso a la red ZeroTier de la cátedra (para la integración con REST, Redis y Kafka)

## Cómo ejecutar

1. Copiar `.env.example` como `.env` y completar los valores (contraseña de la base y credenciales de la cuenta técnica).
2. Levantar la base de datos:
```bash
   docker compose up -d
```
3. Iniciar el servicio:
```bash
   ./mvnw spring-boot:run
```
Flyway crea el esquema automáticamente al iniciar. El servicio queda disponible en el puerto `8081`.

## Configuración

Copiar `.env.example` como `.env` y completar los valores. **El `.env` nunca se sube al repositorio.** La lista completa de variables está en `.env.example`; las principales son:

| Variable | Descripción |
|---|---|
| `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Base de datos PostgreSQL propia del servicio (puerto 5433) |
| `JWT_SECRET` | Clave HS256 en Base64. **Debe ser la misma que en el servicio de turnos** |
| `CATEDRA_API_URL`, `CATEDRA_JWT` | API REST de la cátedra y JWT técnico de la cuenta del proyecto |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_USERNAME`, `REDIS_PASSWORD` | Redis de la cátedra (lectura de `catedra:sync:*`) |
| `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_CONSUMER_GROUP` | Kafka de la cátedra y consumer group asignado |

Parámetros de sincronización (`application.yaml`):

| Propiedad | Valor por defecto | Descripción |
|---|---|---|
| `catalog.sync.on-startup` | `true` | Sincroniza al iniciar el servicio |
| `catalog.sync.kafka-enabled` | `true` | Escucha los avisos `CatalogUpdated` |
| `catalog.sync.check-interval-ms` | `300000` | Verificación periódica (5 min) |
| `catalog.sync.max-attempts` | `3` | Intentos por sincronización |
| `catalog.sync.retry-backoff-ms` | `2000` | Espera base entre intentos (crece: 2 s, 4 s) |

La zona horaria del servicio es **UTC**, conforme al contrato de la cátedra.

## Cómo ejecutar

```bash
docker compose up -d        # base de datos
./mvnw spring-boot:run      # servicio en http://localhost:8081
```
Flyway crea el esquema automáticamente al iniciar. Al arrancar, el servicio sincroniza el catálogo: snapshot si la base está vacía, incremental en caso contrario.

## Pruebas

```bash
./mvnw test
```
Las pruebas de contexto y de persistencia requieren la base de datos de Docker en ejecución. No se depende del servicio central: la cátedra, Redis y Kafka se simulan.

## Endpoints

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/professionals?categoryId&name&enabled&dayOfWeek&time` | JWT | Búsqueda de profesionales (todos los filtros son opcionales) |
| GET | `/api/professionals/{id}` | JWT | Profesional con su categoría y horarios (lo consume el servicio de turnos) |
| GET | `/api/catalog/sync-status` | JWT | Versión local, última sincronización y último error |
| GET | `/actuator/health` | Público | Estado del servicio |

Los errores se devuelven como `application/problem+json` con un `code` estable.

## Documentación

- [Integración con el servicio de la cátedra](docs/integracion_catedra.md)
- [Estrategia de sincronización, idempotencia y recuperación](docs/sincronizacion.md)
- [Modelo de datos y propiedad de los datos](docs/modelo-de-datos.md)
- [Contrato con el servicio de turnos](docs/contrato-turnos.md)
- [Seguridad, autenticación y autorización](docs/seguridad.md)
