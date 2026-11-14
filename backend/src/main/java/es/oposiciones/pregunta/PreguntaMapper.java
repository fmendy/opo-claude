package es.oposiciones.pregunta;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import es.oposiciones.pregunta.PreguntaDtos.FundamentoDto;
import es.oposiciones.pregunta.PreguntaDtos.OpcionDetalle;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaDetalle;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaResumen;
import es.oposiciones.pregunta.PreguntaDtos.Referencia;
import es.oposiciones.pregunta.PreguntaDtos.TemaReferencia;
import es.oposiciones.pregunta.PreguntaDtos.VersionDto;

/**
 * Conversión de preguntas a DTO. Se escribe a mano (no MapStruct) porque combina la
 * pregunta con su versión actual y calcula avisos para el editor.
 */
@Component
public class PreguntaMapper {

	private static final int LONGITUD_RESUMEN = 200;

	private final PreguntaRepositorio preguntas;

	/**
	 * @param preguntas repositorio, para detectar duplicados
	 */
	public PreguntaMapper(PreguntaRepositorio preguntas) {
		this.preguntas = preguntas;
	}

	/**
	 * @param p pregunta con versión actual
	 * @return detalle para el autor o administración
	 */
	public PreguntaDetalle aDetalle(Pregunta p) {
		PreguntaVersion v = p.getVersionActual();
		return new PreguntaDetalle(p.getId(), p.getTipo().name(), p.getEstado().name(), p.getVisibilidad().name(),
				p.getOrigen().name(), p.getDetalleOrigen(), p.getAutorId(), p.getDificultad().name(),
				v.getNumeroVersion(), v.getEnunciado(), v.getExplicacion(), opciones(v), fundamentos(v),
				p.getCategorias().stream().sorted(Comparator.comparing(c -> c.getNombre()))
						.map(c -> new Referencia(c.getId(), c.getNombre())).toList(),
				p.getTemas().stream().sorted(Comparator.comparing(t -> t.getId()))
						.map(t -> new TemaReferencia(t.getId(), t.getTitulo(), t.getOposicion().getId(),
								t.getOposicion().getTitulo()))
						.toList(),
				p.getVersion(), avisos(p, v), p.isSoloEnExamen(), p.isRevisionVigencia(), p.getEmpresaId(),
				p.isObsoleta(), p.getMotivoObsoleta());
	}

	/**
	 * @param p pregunta con versión actual
	 * @return resumen para listados
	 */
	public PreguntaResumen aResumen(Pregunta p) {
		PreguntaVersion v = p.getVersionActual();
		String enunciado = v.getEnunciado().length() > LONGITUD_RESUMEN
				? v.getEnunciado().substring(0, LONGITUD_RESUMEN) + "…" : v.getEnunciado();
		Instant fecha = p.getFechaModificacion() != null ? p.getFechaModificacion() : p.getFechaCreacion();
		return new PreguntaResumen(p.getId(), p.getTipo().name(), p.getEstado().name(), enunciado,
				v.getNumeroVersion(), p.getDificultad().name(), fecha, p.isRevisionVigencia(), p.getVisibilidad().name(),
				p.isObsoleta());
	}

	/**
	 * @param v versión
	 * @return versión histórica
	 */
	public VersionDto aVersion(PreguntaVersion v) {
		return new VersionDto(v.getNumeroVersion(), v.getFechaCreacion(), v.getCreadoPor(), v.getEnunciado(),
				v.getExplicacion(), opciones(v), fundamentos(v));
	}

	private static List<OpcionDetalle> opciones(PreguntaVersion v) {
		return v.getOpciones().stream()
				.map(o -> new OpcionDetalle(o.getId(), o.getOrden(), o.getTexto(), o.isCorrecta(), o.isPosicionFija()))
				.toList();
	}

	private static List<FundamentoDto> fundamentos(PreguntaVersion v) {
		return v.getFundamentos().stream()
				.map(f -> new FundamentoDto(f.getNorma().getId(), f.getNorma().getTitulo(), f.getArticulo(), f.getUrl()))
				.toList();
	}

	private List<String> avisos(Pregunta p, PreguntaVersion v) {
		List<String> avisos = new ArrayList<>();
		for (OpcionRespuesta o : v.getOpciones()) {
			if (!o.isPosicionFija() && NormalizadorPregunta.seRefiereAOtras(o.getTexto())) {
				avisos.add("La opción \"" + o.getTexto() + "\" parece referirse a otras opciones; como se muestran "
						+ "barajadas, márcala con posición fija.");
			}
		}
		List<Long> iguales = preguntas.conHash(v.getHashNormalizado()).stream()
				.filter(id -> !id.equals(p.getId())).toList();
		if (!iguales.isEmpty()) {
			avisos.add("Hay otra pregunta con el mismo contenido (id " + iguales.getFirst() + ").");
		}
		return avisos;
	}
}
