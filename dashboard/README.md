# Dashboard COD — C14 (etapa 5)

Cliente web de demostración, no conectado al backend. Implementado con HTML, CSS y JavaScript modular sin dependencias de npm, servicios externos, cuentas ni claves. La lógica de presentación consume `FixtureProvider.snapshot()`; su sustitución por un adaptador de red requiere acordar el contrato de etapa 7. No se ha implementado autenticación, asignación real por operador ni API de terceros. C15 es un componente distinto y su dueño debe acordarse.

## Iniciar (Node.js 20 o superior)

```powershell
npm test
npm run build
npm start
```

Abrir http://127.0.0.1:5173. `PORT` permite elegir otro puerto. El servidor escucha únicamente en localhost. No requiere `npm install`.

## Funciones verificables

- Supervisión: filtros combinables por zona, circuito, estado y búsqueda; inventario, mapa esquemático interactivo, detalle del transformador y medidores asociados.
- Eventos: listado de alarmas y reportes ficticios, filtro de prioridad candidata.
- Balance: vista de resultados ilustrativos por circuito, diferencias y porcentajes sobre agregados de ejemplo; no utiliza datos históricos reales ni pretende implementar R7.
- La interfaz se adapta a escritorio y móvil. No se inventan credenciales ni se presentan mediciones simuladas como reales. Recargar datos vuelve a leer el escenario fijo, no simula una conexión en vivo.

## Integración futura

C14 requiere IMapaEstadoRed e IVisualizacionZonasOperador (C7), IAsignacionZonasCircuitos e IConsultaAsignaciones (C5), IConsultaResultadosBalance (C9), IGestionUsuariosRoles (C10) e IAutenticacionSesiones (C11). Los nombres están en el documento corregido; no fijan aún endpoints, JSON ni autenticación. Acordar las rutas, versión, formato, paginación, autorización y mecanismo de actualización con P4 y P1. El mapa real necesita coordenadas/topología aprobadas; la cartografía de esta etapa es un esquema ilustrativo. La integración del núcleo R7 es responsabilidad de la etapa 8 con P2.
