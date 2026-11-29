# Seguridad, autenticación y autorización

## Autenticación
- El servicio de catálogo **no gestiona usuarios propios**: funciona como *resource server* y valida JWT **HS256** firmados con el `JWT_SECRET` compartido con el servicio de turnos (claim `auth` para los roles, formato JHipster).
- Acepta el JWT de los **usuarios finales** (emitido por turnos al iniciar sesión) y el **JWT de servicio** de turnos (`ROLE_SERVICE`).
- Se valida la firma y la vigencia del token; si no es válido, se responde `401`.

## Autorización
- Todos los endpoints exigen JWT, salvo `/actuator/health`.
- La búsqueda y el estado de la sincronización están disponibles para usuarios autenticados; el detalle de un profesional también lo consume turnos con su JWT de servicio.

## Credenciales de integración
- El JWT técnico de la cátedra (`CATEDRA_JWT`) y la contraseña de Redis solo se leen del `.env`; nunca se exponen a la aplicación móvil ni se registran en logs.
- El acceso a Redis se limita a las claves de lectura `catedra:sync:*` permitidas por la ACL asignada.
- `.env.example` documenta las variables sin valores sensibles.

## Respuestas de error
Formato `application/problem+json` con un `code` estable y sin detalles internos (`ApiExceptionHandler`).

Pruebas: `ProfessionalSearchSecurityTest`, `JwtValidationTest` y `ProfessionalByIdEndpointTest`.