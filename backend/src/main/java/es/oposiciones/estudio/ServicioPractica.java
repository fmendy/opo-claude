package es.oposiciones.estudio;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.estudio.RespuestaUsuario.CanalRespuesta;
import es.oposiciones.estudio.RespuestaUsuario.OrigenRespuesta;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.OpcionRespuesta;
import es.oposiciones.pregunta.PracticaDtos.ArticuloConPreguntas;
import es.oposiciones.pregunta.PracticaDtos.Cobertura;
import es.oposiciones.pregunta.PracticaDtos.NormaConPreguntas;
import es.oposiciones.pregunta.PracticaDtos.PeticionAleatoria;
import es.oposiciones.pregunta.PracticaDtos.PreguntaPractica;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoDto;
import es.oposiciones.pregunta.PreguntaVersion;
import es.oposiciones.pregunta.ServicioPreguntaAleatoria;

/**
 * Práctica con preguntas aleatorias (plan §7.1): pedir una pregunta y corregirla.
 * Para los anónimos no se guarda nada; para los registrados se guarda cada respuesta.
 */
@Service
public class ServicioPractica {

	private final ServicioPreguntaAleatoria aleatorias;
	private final RespuestaUsuarioRepositorio respuestas;
	private final ServicioRespuestas registro;
	private final Clock reloj;
	private final int recientesAEvitar;

	/**
	 * @param aleatorias       sorteo de preguntas
	 * @param respuestas       repositorio de respuestas
	 * @param registro         registro de respuestas y repaso
	 * @param reloj            reloj UTC
	 * @param recientesAEvitar cuántas respuestas recientes del usuario se evitan al sortear
	 */
	public ServicioPractica(ServicioPreguntaAleatoria aleatorias, RespuestaUsuarioRepositorio respuestas,
			ServicioRespuestas registro, Clock reloj,
			@Value("${opo.practica.recientes-a-evitar:30}") int recientesAEvitar) {
		this.aleatorias = aleatorias;
		this.respuestas = respuestas;
		this.registro = registro;
		this.reloj = reloj;
		this.recientesAEvitar = recientesAEvitar;
	}

	/**
	 * @param peticion filtros de la práctica
	 * @return preguntas disponibles y cuántas ha respondido ya el usuario
	 */
	@PreAuthorize("isAuthenticated()")
	public Cobertura cobertura(PeticionAleatoria peticion) {
		return aleatorias.cobertura(peticion);
	}

	/**
	 * @return normas citadas por preguntas que se pueden practicar
	 */
	public List<NormaConPreguntas> normas() {
		return aleatorias.normasConPreguntas();
	}

	/**
	 * @param normaId norma
	 * @return sus artículos con preguntas
	 */
	public List<ArticuloConPreguntas> articulos(long normaId) {
		return aleatorias.articulos(normaId);
	}

	/**
	 * Resultado de corregir una pregunta. En las de desarrollo no hay corrección: solo se
	 * devuelve la explicación para que el usuario se compare.
	 *
	 * @param correcta         si acertó ({@code null} en desarrollo)
	 * @param opcionCorrectaId opción correcta ({@code null} en desarrollo)
	 * @param opcionElegidaId  opción enviada ({@code null} = en blanco)
	 * @param explicacion      explicación
	 * @param fundamentos      fundamento legal
	 * @param guardada         si la respuesta se ha guardado (solo usuarios registrados)
	 * @param repaso           caja y próxima revisión tras esta respuesta (solo usuarios registrados)
	 */
	public record Correccion(Boolean correcta, Long opcionCorrectaId, Long opcionElegidaId, String explicacion,
			List<FundamentoDto> fundamentos, boolean guardada, RepasoDtos.EstadoRepaso repaso) {
	}

	/**
	 * @param peticion alcance del sorteo
	 * @return pregunta aleatoria con las opciones barajadas
	 */
	@Transactional(readOnly = true)
	public PreguntaPractica aleatoria(PeticionAleatoria peticion) {
		if (Boolean.TRUE.equals(peticion.soloNuevas()) && UsuarioActual.idOrNull() == null) {
			throw ErrorNegocio.reglaIncumplida("solo-con-sesion", "Para ver solo preguntas nuevas tienes que entrar.");
		}
		Set<Long> evitar = new HashSet<>();
		if (peticion.excluirIds() != null) {
			evitar.addAll(peticion.excluirIds());
		}
		Long usuario = UsuarioActual.idOrNull();
		if (usuario != null) {
			evitar.addAll(respuestas.preguntasRecientes(usuario, recientesAEvitar));
		}
		return aleatorias.sortear(peticion, evitar);
	}

	/**
	 * Corrige por el id de la opción elegida, nunca por su posición en pantalla.
	 *
	 * @param preguntaId pregunta
	 * @param versionId  versión que se mostró
	 * @param opcionId   opción elegida ({@code null} = en blanco)
	 * @param tiempoMs   tiempo empleado (opcional)
	 * @param origen     ALEATORIA (por defecto) o REPASO
	 * @return corrección
	 */
	@Transactional
	public Correccion corregir(long preguntaId, long versionId, Long opcionId, Integer tiempoMs, String origen) {
		return corregir(preguntaId, versionId, opcionId, tiempoMs, origen, false);
	}

	/**
	 * Corrige por el id de la opción elegida, nunca por su posición en pantalla.
	 *
	 * @param preguntaId pregunta
	 * @param versionId  versión que se mostró
	 * @param opcionId   opción elegida ({@code null} = en blanco)
	 * @param tiempoMs   tiempo empleado (opcional)
	 * @param origen     ALEATORIA (por defecto) o REPASO
	 * @param dudosa     si el usuario marcó «Dudo» (solo cuenta si eligió una opción)
	 * @return corrección
	 */
	@Transactional
	public Correccion corregir(long preguntaId, long versionId, Long opcionId, Integer tiempoMs, String origen,
			boolean dudosa) {
		return corregir(preguntaId, versionId, opcionId, tiempoMs, origen, dudosa, CanalRespuesta.WEB);
	}

	/**
	 * Corrige por el id de la opción elegida, nunca por su posición en pantalla.
	 *
	 * @param preguntaId pregunta
	 * @param versionId  versión que se mostró
	 * @param opcionId   opción elegida ({@code null} = en blanco)
	 * @param tiempoMs   tiempo empleado (opcional)
	 * @param origen     ALEATORIA (por defecto) o REPASO
	 * @param dudosa     si el usuario marcó «Dudo» (solo cuenta si eligió una opción)
	 * @param canal      por dónde llegó la respuesta
	 * @return corrección
	 */
	@Transactional
	public Correccion corregir(long preguntaId, long versionId, Long opcionId, Integer tiempoMs, String origen,
			boolean dudosa, CanalRespuesta canal) {
		OrigenRespuesta tipo = origen == null || origen.isBlank() || "ALEATORIA".equalsIgnoreCase(origen.strip())
				? OrigenRespuesta.ALEATORIA
				: "REPASO".equalsIgnoreCase(origen.strip()) ? OrigenRespuesta.REPASO : null;
		if (tipo == null) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido", "El origen es ALEATORIA o REPASO.");
		}
		PreguntaVersion v = aleatorias.versionParaCorregir(preguntaId, versionId);
		List<FundamentoDto> fundamentos = v.getFundamentos().stream().map(FundamentoDto::de).toList();
		if (v.getPregunta().getTipo() == TipoPregunta.DESARROLLO) {
			return new Correccion(null, null, null, v.getExplicacion(), fundamentos, false, null);
		}
		if (opcionId != null && v.getOpciones().stream().noneMatch(o -> o.getId().equals(opcionId))) {
			throw ErrorNegocio.reglaIncumplida("opcion-de-otra-version",
					"La opción elegida no pertenece a la pregunta mostrada.");
		}
		OpcionRespuesta correcta = v.opcionCorrecta();
		boolean acierto = correcta.getId().equals(opcionId);
		Long usuario = UsuarioActual.idOrNull();
		RepasoPregunta repaso = null;
		if (usuario != null) {
			repaso = registro.registrar(new RespuestaUsuario(usuario, v.getId(), opcionId, acierto,
					dudosa && opcionId != null, tipo, tiempoMs,
					reloj.instant()).porCanal(canal), preguntaId);
		}
		return new Correccion(acierto, correcta.getId(), opcionId, v.getExplicacion(), fundamentos, usuario != null,
				RepasoDtos.EstadoRepaso.de(repaso));
	}
}
