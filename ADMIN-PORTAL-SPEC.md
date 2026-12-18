# Panel de administración (portal del cliente)

> Estado: **implementado**. Este documento describe lo que hace hoy. El código vive en
> `frontend/src/components/Portal/` y `backend/src/routes/admin.routes.js`.

## Qué es

El área donde el responsable de cada empresa (rol `tenant-admin`) administra su cuenta de TireOps y
supervisa su flota, separada de la operación diaria. El usuario operativo no la ve. Es una sección
protegida dentro de la misma app, bajo `/admin`, no un sitio aparte.

## Secciones

| Ruta | Qué hace | Endpoints |
|------|----------|-----------|
| `/admin` | Resumen de la flota: cubiertas por estado, en circulación vs en depósito, vehículos, señales de atención | `GET /api/admin/summary` |
| `/admin/usuarios` | Crear, editar, activar o desactivar usuarios y restablecer el acceso. Sin registro público | `/api/admin/users...` |
| `/admin/empresa` | Datos de la empresa, estados configurables, máscara de patente, prefijo de código, `autoPrint` | `GET/PATCH /api/admin/company` |
| `/admin/comprobantes` | Histórico de comprobantes, con reimpresión | `GET /api/admin/receipts` |
| `/admin/comprobante` | Editor del diseño del comprobante (logo, secciones, pie) | `PATCH /api/admin/company` |
| `/admin/reportes` | Km por marca y por vehículo, mapa de calor de desgaste por posición del eje | `GET /api/admin/reports...` |
| `/admin/cuenta` | Contraseña y código de recuperación del propio usuario | `/api/auth/...` |
| `/admin/guia` | Guía de uso del administrador | |

Todas las acciones exigen `tenant-admin` (`requireRole` en el backend). Las acciones sensibles piden
confirmación. Un admin no puede desactivarse a sí mismo si es el único.

## Fuera de alcance

- Super-admin del SaaS: el alta de clientes se hace con `backend/scripts/provision-tenant.js`.
- Facturación y planes.
- **Permisos por usuario** (más fino que operativo y admin): se está diseñando aparte, todavía no hay spec.
