import { describe, expect, it } from 'vitest'

import { bloques, urlImagen } from './tablas'

describe('bloques', () => {
  it('separa párrafos, tablas e imágenes del contenido', () => {
    const texto = 'Primer párrafo\n\n| A | B |\n|---|---|\n| 1 | 2 |\n![Captura de Word](imagen:aux25-pi-word)\nÚltimo'
    expect(bloques(texto)).toEqual([
      { tipo: 'parrafo', texto: 'Primer párrafo' },
      { tipo: 'tabla', filas: [['A', 'B'], ['1', '2']] },
      { tipo: 'imagen', clave: 'aux25-pi-word', texto: 'Captura de Word' },
      { tipo: 'parrafo', texto: 'Último' },
    ])
  })

  it('deja como texto una imagen que no es del contenido o no ocupa la línea entera', () => {
    expect(bloques('![x](https://ejemplo.com/a.png)')).toEqual([{ tipo: 'parrafo', texto: '![x](https://ejemplo.com/a.png)' }])
    expect(bloques('Ver ![x](imagen:a)')).toEqual([{ tipo: 'parrafo', texto: 'Ver ![x](imagen:a)' }])
  })

  it('construye la URL pública de la imagen', () => {
    expect(urlImagen('aux25-pi-word')).toBe('/api/v1/imagenes/aux25-pi-word')
  })
})
