# Auditoría y reparación del fallo de Release — 2026-12-22

## Alcance

Se inspeccionó la ejecución de Release `51059622090`, el artefacto `Plexoh-UnitTest-Reports-Release`, el workflow `.github/workflows/release-apk.yml`, y la prueba `KaraokeStudioWorkerAndSchedulerTest.kt` en `main` y `Remejoras-Cambios`.

## Evidencia confirmada

- En los reportes del Release fallido, 6 de los 7 casos de `KaraokeStudioWorkerAndSchedulerTest` fallaron tanto en Mobile como en TV.
- Los fallos agotaron el tiempo de espera mientras WorkManager permanecía en estado `ENQUEUED`; por sí solos no demuestran un defecto del motor ONNX ni del procesamiento de audio.
- El workflow de Release forzaba `actions/checkout` a `main`, incluso cuando la ejecución se iniciaba manualmente desde otra rama.
- La versión de la prueba en `Remejoras-Cambios` ya contiene intentos explícitos de liberar restricciones y demoras del WorkManager TestDriver. La versión de `main` no contiene ese ajuste.
- Por ello, una ejecución de Release desde `main` no estaba validando ese ajuste existente en la rama de trabajo.

## Reparación aplicada en esta rama

En `.github/workflows/release-apk.yml`:

1. El checkout ahora usa el commit que disparó la ejecución, en lugar de forzar silenciosamente `main`.
2. El job de publicación queda condicionado a `github.ref == 'refs/heads/main'`. Una ejecución manual desde una rama de trabajo no puede publicar un Release.
3. Se conserva la condición existente: las pruebas unitarias deben finalizar correctamente antes de compilar, firmar y publicar APKs.

## Lo que no se hizo

- No se modificó `main`, no se fusionó ninguna rama ni PR y no se publicó ningún Release.
- No se omitieron pruebas, no se cambiaron los resultados esperados para ocultar fallos y no se atribuyó el problema a producción sin evidencia.
- No se inició manualmente una nueva ejecución de workflow.

## Validación pendiente

- La reparación del workflow está comprometida en `Remejoras-Cambios`; falta que el CI automático de esa rama confirme que el YAML y las comprobaciones siguen funcionando.
- Para que el Release de `main` se beneficie de la corrección del TestDriver, el cambio de la prueba debe integrarse en `main` mediante el proceso de revisión autorizado. No se debe publicar hasta que las pruebas Mobile y TV pasen.
- Si los tests continúan en `ENQUEUED` después de integrar el ajuste, revisar inicialización/configuración de WorkManager, executor y TestDriver con el nuevo log; no aumentar timeouts como sustituto de corregir la causa.

## Referencias

- Ejecución fallida: https://github.com/cdg3888/Plexoh-F2/actions/runs/51059622090
- Workflow corregido: https://github.com/cdg3888/Plexoh-F2/blob/Remejoras-Cambios/.github/workflows/release-apk.yml
- Prueba actualizada en rama de trabajo: https://github.com/cdg3888/Plexoh-F2/blob/Remejoras-Cambios/app/src/test/java/com/cdgapp/plexoh/karaoke/KaraokeStudioWorkerAndSchedulerTest.kt
