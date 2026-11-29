# Sincronización del catálogo

El servicio mantiene una copia local del catálogo de la cátedra y la conserva actualizada combinando **snapshot (REST)**, **cambios incrementales (Redis)** y **avisos (Kafka)**.

## Disparadores
Tres adaptadores de entrada solicitan la sincronización a `KeepCatalogUpToDateUseCase`:

| Disparador | Cuándo |
|---|---|
| `CatalogStartupSynchronizer` | Una vez, al terminar de iniciar el servicio |
| `CatalogPeriodicSynchronizer` | Cada 5 minutos (recupera avisos perdidos) |
| `CatalogUpdatedKafkaListener` → `HandleCatalogUpdatedUseCase` | Con cada aviso `CatalogUpdated` |

## Decisión: snapshot o incremental (`KeepCatalogUpToDateUseCaseImpl`)
1. **Base vacía** → snapshot completo.
2. Si no, **incremental** (`ApplyCatalogChangesUseCaseImpl`):
    - Lee la ventana de versiones de `catedra:sync:metadata` (`currentVersion`, `oldestAvailableVersion`).
    - Si la versión local ya es la actual → `UP_TO_DATE`.
    - Si la versión siguiente a la local quedó fuera de la ventana → **discontinuidad** → snapshot.
    - Si no, aplica las versiones pendientes **una por una y en orden**: para cada versión lee `catedra:sync:changes:{v}` (IDs modificados) y el estado vigente de cada entidad en los hashes de Redis.
3. No existe un retraso máximo fijo: depende de la ventana que conserve Redis.

## Consistencia
- **Una versión = una transacción** (`JpaCatalogRepositoryAdapter.applyIncrementalUpdate`): se guarda completa o no se guarda. Solo se acepta exactamente la versión siguiente; nunca se saltea una.
- El **snapshot** reemplaza la copia completa en una sola transacción; si falla, los datos anteriores quedan intactos.
- En el catálogo no hay borrados físicos: una baja llega como `enabled = false`, por lo que aplicar un cambio es siempre insertar o actualizar.
- Solo un proceso de sincronización corre a la vez (`synchronized`).

## Idempotencia y mensajes duplicados
Kafka entrega al menos una vez. `HandleCatalogUpdatedUseCaseImpl`:
- Ignora un `eventId` ya registrado en `processed_event`.
- Ignora un aviso cuya versión ya está aplicada localmente.
- Registra el `eventId` solo si la sincronización terminó bien.

Además, la persistencia ignora una versión ya aplicada (doble protección).

## Mensajes malformados
El listener recibe el valor como texto: un JSON inválido o incompleto se registra y se descarta sin interrumpir el consumo. Con `ack-mode: record`, el offset se confirma al terminar el procesamiento.

## Fallas y reintentos
- Hasta **3 intentos** por sincronización, con espera creciente (2 s, 4 s).
- Si fallan todos, el resultado es `FAILED`, el error queda en `lastError` (visible en `/api/catalog/sync-status`) y la verificación periódica vuelve a intentar.
- Durante una falla, la búsqueda sigue funcionando con la última copia local válida.
- Timeouts del cliente REST de la cátedra configurados en `CatedraClientConfig`.

## Caso real verificado (16/11/2026)
Con la versión local 57 y la ventana de Redis ya sin la versión 58, el servicio detectó la discontinuidad, aplicó un snapshot y quedó en la versión 300. Los avisos 293–300 que llegaron después se descartaron por estar ya aplicados.