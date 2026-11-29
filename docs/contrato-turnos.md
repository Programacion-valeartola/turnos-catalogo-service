# Contrato con el servicio de turnos

## Operación
`GET /api/professionals/{id}`

Devuelve un profesional con su categoría y sus horarios semanales vigentes, a partir de la copia local. Implementación: `ProfessionalSearchController` → `GetProfessionalUseCase`.

## Autenticación
`Authorization: Bearer <JWT>`. El servicio de turnos usa un **JWT de servicio**:
- HS256 firmado con el `JWT_SECRET` compartido.
- `sub = turnos-service`, rol `ROLE_SERVICE` en el claim `auth`, vigencia de 5 minutos.

## Respuesta (`ProfessionalResponse`)
- Datos del profesional: identificador, nombre, apellido y `enabled` (un profesional deshabilitado se informa explícitamente para que turnos no inicie reservas).
- Categoría del profesional.
- `schedules`: horarios semanales con `dayOfWeek`, `startTime`, `endTime`, `slotDurationMinutes` y `enabled`.

## Errores
| Situación | HTTP | `code` |
|---|---|---|
| Sin token o token inválido | 401 | — |
| Profesional inexistente | 404 | `PROFESSIONAL_NOT_FOUND` |
| Identificador con formato inválido | 400 | `VALIDATION_ERROR` |

Pruebas: `ProfessionalByIdEndpointTest` y `GetProfessionalUseCaseImplTest`.