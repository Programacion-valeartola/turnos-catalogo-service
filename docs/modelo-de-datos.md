# Modelo de datos y propiedad de los datos

## Tablas (migración `V1__esquema_inicial_catalogo.sql`)

| Tabla (entidad) | Contenido |
|---|---|
| Categorías (`ProfessionalCategoryEntity`) | Especialidades del catálogo |
| Profesionales (`ProfessionalEntity`) | Profesionales, con su categoría y `enabled` |
| Horarios semanales (`WeeklyScheduleEntity`) | Día, hora de inicio y fin, duración del turno y `enabled` |
| Estado de sincronización (`CatalogSyncStateEntity`) | **Una sola fila**: versión local, fecha y tipo de la última sincronización, último error |
| Eventos procesados (`ProcessedEventEntity`) | `eventId` de los avisos de Kafka ya procesados |

Los identificadores de categorías, profesionales y horarios son los mismos que asigna la cátedra, lo que permite aplicar los cambios incrementales por ID.

## Propiedad de los datos
- **La cátedra es la fuente autoritativa** del catálogo. Este servicio guarda una **copia local** y nunca la modifica por su cuenta.
- **El servicio de catálogo es la única fuente local vigente** del catálogo para el sistema: la búsqueda usa exclusivamente esta copia y el servicio de turnos la consulta mediante el endpoint interno, sin mantener réplica propia.
- La base de datos es exclusiva de este servicio; ningún otro servicio accede a ella directamente.