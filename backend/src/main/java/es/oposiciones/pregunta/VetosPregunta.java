package es.oposiciones.pregunta;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.contenido.EventosContenido.CategoriaAEliminar;
import es.oposiciones.contenido.EventosContenido.TemaAEliminar;

/**
 * Impide borrar temas o categorías que todavía usan preguntas.
 */
@Component
public class VetosPregunta {

	private final PreguntaRepositorio preguntas;

	/**
	 * @param preguntas repositorio de preguntas
	 */
	public VetosPregunta(PreguntaRepositorio preguntas) {
		this.preguntas = preguntas;
	}

	/**
	 * @param evento tema que se va a borrar
	 */
	@EventListener
	public void alEliminarTema(TemaAEliminar evento) {
		if (preguntas.existsByTemasId(evento.temaId())) {
			throw ErrorNegocio.reglaIncumplida("tema-con-preguntas",
					"Hay preguntas asociadas a este tema. Reasígnalas antes de borrarlo.");
		}
	}

	/**
	 * @param evento categoría que se va a borrar
	 */
	@EventListener
	public void alEliminarCategoria(CategoriaAEliminar evento) {
		if (preguntas.existsByCategoriasId(evento.categoriaId())) {
			throw ErrorNegocio.reglaIncumplida("categoria-con-preguntas",
					"Hay preguntas en esta categoría. Reasígnalas antes de borrarla.");
		}
	}
}
