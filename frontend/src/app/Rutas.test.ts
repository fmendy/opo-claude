import fuente from './App.tsx?raw'

/**
 * Las pantallas de administración solo se muestran a administradores. Revisa el código de
 * las rutas para que cualquier ruta `admin…` nueva tenga que declarar el rol (el servidor
 * aplica igualmente sus permisos; ver SoloAdministradoresTest en el backend).
 */
describe('rutas de administración', () => {
  it('todas exigen el rol ADMINISTRADOR', () => {
    const bloques = [...fuente.matchAll(/path: '(admin[^']*)',([\s\S]*?)(?=\n {6}\{|\n {4}\])/g)]
    expect(bloques.length).toBeGreaterThan(10)
    for (const [, ruta, cuerpo] of bloques) {
      expect({ ruta, protegida: (cuerpo ?? '').includes('<RutaProtegida rol="ADMINISTRADOR">') }).toEqual({ ruta, protegida: true })
    }
  })
})
