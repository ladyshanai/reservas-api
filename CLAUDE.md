# reservas-api

Backend de la app de reservas multiempresa (primer cliente: CS viajes y comisiones).
Spring Boot + PostgreSQL + Flyway. Paquete raíz `com.reservas.api`.

## Forma de trabajo (obligatoria)

- No se escribe código sin la aprobación de Pau en cada paso: primero se propone el paso, se espera el OK y recién ahí se escribe.
- Al terminar cada paso se entrega un resumen con la explicación de lo hecho.
- Se responde en español.

## Reglas de código

- **Java 21** siempre.
- **SOLID, KISS, DRY y YAGNI.**
- **Seguridad como prioridad**, tanto en el código como en la app. Ante la duda, se elige la opción más segura.
- **Inyección de dependencias solo por constructor.** No se usa `@Autowired`, ni en campos ni en constructores. Con un solo constructor Spring lo usa solo. Los valores de configuración van como parámetro del constructor con `@Value`. En los tests también: `src/test/resources/junit-platform.properties` activa `spring.test.constructor.autowire.mode=all`.
- **Código en inglés**: paquetes, clases, entidades, DTOs, métodos y tablas. Los mensajes de error y los logs pueden ir en español.
- **APIs REST** bajo `/api/v1`, con recursos en plural y verbos HTTP correctos.
- **Errores controlados:** se lanzan excepciones propias que heredan de `BusinessException` (`NotFoundException`, `ConflictException`, `BusinessRuleException` para 422, etc.). Nunca se devuelven errores armados a mano en un controller.
- **Manejo centralizado:** `GlobalExceptionHandler` (`@RestControllerAdvice`) convierte toda excepción en `ProblemDetail` con mensajes personalizados en español. Se atienden ahí también los 401 y 403 de Spring Security. Nunca se exponen stack traces ni detalles internos.
- **Carpetas ordenadas** (ver Arquitectura).
- Las reglas del negocio (días, horarios, cupos, precios) son datos en la base, nunca valores fijos en el código.
- Nunca se suben `.env` ni secretos al repositorio.

## Arquitectura: monolito modular

- Es una sola app y una sola base, fácil y barata de desplegar en un VPS.
- Cada módulo es un paquete con sus capas adentro: `domain`, `repository`, `service` y `web` (con `web/dto`). Así cada tema queda aislado y se respeta SOLID.
  - `common/`: configuración, excepciones, seguridad, multiempresa (`tenant`, `persistence`), almacenamiento y web.
  - `core/`: company, user, offering, slot, booking, rate y blockedperiod.
  - `transfers/`: traslado de pasajeros, paquetería y viaje exclusivo.
  - `payment/`: pago de reservas (puerto `PaymentGateway`, adaptador simulado por ahora).
  - `notification/`: envío del código de reserva por WhatsApp o SMS (puerto `MessageSender`, adaptador simulado por ahora). Escucha el evento `BookingCreated` después del commit y en segundo plano; si el envío falla, la reserva sigue igual.
- Si algún día un módulo crece mucho, se puede separar sin rehacer todo.
- **Hexagonal (puertos y adaptadores) solo para lo que depende de afuera:** pagos, notificaciones por WhatsApp o mail, y almacenamiento de fotos. El dominio define una interfaz y la implementación concreta se cambia sin tocar la lógica. Por ejemplo, `FileStorage` con `LocalFileStorage`.

## Multiempresa

- Las tablas son compartidas y llevan `company_id`. Las entidades usan `@TenantId` (Hibernate). Si no hay empresa en contexto, el resolver falla cerrado (id -1).
- Fuera de una sesión (registro, endpoints públicos, jobs) se usa `TenantContext.runAs(companyId, ...)`. Adentro se llama a un bean `@Transactional`, para que la sesión de Hibernate se abra con la empresa ya puesta.
- `TenantIsolationTest` no se borra ni se desactiva.

## Seguridad

- Sesión con cookie HttpOnly y CSRF para SPA: cookie `XSRF-TOKEN` y header `X-XSRF-TOKEN`.
- En `SecurityConfig` todo es `denyAll` salvo lo que se abre a propósito:
  - Login y registro.
  - `GET /api/v1/csrf-token`.
  - `GET /api/v1/public/**`, que es de solo lectura y no tiene datos personales.
  - `/api/v1/admin/**` pide el rol ADMIN.
- El login tiene un límite de intentos (`LoginAttemptLimiter`).
- Las fotos se validan por magic bytes y se re-codifican, lo que les saca el EXIF.

## Comandos

- Base local: `docker compose up -d` (lee `.env`).
- Tests: `./mvnw test`. Usan Testcontainers y el `Clock` de la app, nunca `LocalDate.now()`.
- Correr: `./mvnw spring-boot:run`.
