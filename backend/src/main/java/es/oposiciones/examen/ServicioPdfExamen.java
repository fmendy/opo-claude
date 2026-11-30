package es.oposiciones.examen;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.contenido.ServicioImagenes;
import es.oposiciones.examen.GeneradorPdfExamen.Cuaderno;
import es.oposiciones.examen.GeneradorPdfExamen.PreguntaCuaderno;
import es.oposiciones.examen.GeneradorPdfExamen.SeccionCuaderno;
import es.oposiciones.pregunta.BarajadorOpciones;
import es.oposiciones.pregunta.OpcionRespuesta;
import es.oposiciones.pregunta.PreguntaVersion;

/**
 * Paquete PDF de un examen oficial o de una plantilla (plan §7.2). El orden de las opciones
 * se decide una vez al generar el paquete (barajado salvo en los oficiales, que conservan el
 * del cuestionario) y lo comparten los tres documentos.
 */
@Service
public class ServicioPdfExamen {

	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final ServicioExamenOficial examenes;
	private final ServicioPlantilla plantillas;
	private final ServicioImagenes imagenes;

	/**
	 * @param examenes   exámenes oficiales
	 * @param plantillas plantillas
	 * @param imagenes   imágenes que citan los enunciados
	 */
	public ServicioPdfExamen(ServicioExamenOficial examenes, ServicioPlantilla plantillas, ServicioImagenes imagenes) {
		this.examenes = examenes;
		this.plantillas = plantillas;
		this.imagenes = imagenes;
	}

	/**
	 * @param id examen oficial publicado
	 * @return ZIP con el examen, la hoja de respuestas y las soluciones
	 */
	@Transactional(readOnly = true)
	public byte[] oficial(long id) {
		ExamenOficial e = examenes.publicado(id);
		var c = e.getConvocatoria();
		List<String> cabecera = new ArrayList<>();
		cabecera.add(c.getOposicion().getTitulo() + " · " + c.getTitulo());
		cabecera.add(datos(e.getFecha() == null ? null : FECHA.format(e.getFecha()), e.getDuracionMinutos()));
		if (e.getEnlaceCuestionario() != null) {
			cabecera.add("Cuestionario original: " + e.getEnlaceCuestionario());
		}
		List<String> instrucciones = new ArrayList<>();
		long optativas = e.getSecciones().stream().filter(s -> !s.isObligatorio()).count();
		if (optativas > 0) {
			instrucciones.add("Resuelva las partes obligatorias y " + e.getSupuestosAResolver() + " de los " + optativas
					+ " supuestos optativos; indique en la hoja de respuestas cuál ha elegido.");
		}
		instrucciones.add(puntuacion(e));
		Map<Long, List<PreguntaCuaderno>> porSeccion = new LinkedHashMap<>();
		e.getSecciones().forEach(s -> porSeccion.put(s.getId(), new ArrayList<>()));
		List<PreguntaCuaderno> sinSeccion = new ArrayList<>();
		int numero = 1;
		for (PreguntaExamenOficial pe : e.getPreguntas()) {
			PreguntaVersion v = pe.getPregunta().getVersionActual();
			List<OpcionRespuesta> opciones = e.isBarajarOpciones() ? BarajadorOpciones.barajar(v.getOpciones()) : v.getOpciones();
			PreguntaCuaderno p = pregunta(numero++, v, opciones);
			(pe.getSeccion() == null ? sinSeccion : porSeccion.get(pe.getSeccion().getId())).add(p);
		}
		List<SeccionCuaderno> secciones = new ArrayList<>();
		if (!sinSeccion.isEmpty()) {
			secciones.add(new SeccionCuaderno(null, null, sinSeccion));
		}
		for (SeccionExamen s : e.getSecciones()) {
			if (!porSeccion.get(s.getId()).isEmpty()) {
				secciones.add(new SeccionCuaderno(s.getTitulo() + (s.isObligatorio() ? "" : " (optativo)"), s.getEnunciado(),
						porSeccion.get(s.getId())));
			}
		}
		Map<String, byte[]> figuras = imagenes.datos(ServicioImagenes.referencias(
				secciones.stream().map(SeccionCuaderno::enunciado).toList()));
		return GeneradorPdfExamen.paquete(new Cuaderno(e.getTitulo(), cabecera, instrucciones, secciones, figuras));
	}

	/**
	 * @param id plantilla pública o propia (si es aleatoria, cada paquete es un sorteo nuevo)
	 * @return ZIP con el examen, la hoja de respuestas y las soluciones
	 */
	@Transactional(readOnly = true)
	public byte[] plantilla(long id) {
		PlantillaExamen p = plantillas.paraPdf(id);
		List<PreguntaVersion> versiones = plantillas.preguntasPara(p);
		List<PreguntaCuaderno> preguntas = new ArrayList<>();
		for (int n = 0; n < versiones.size(); n++) {
			PreguntaVersion v = versiones.get(n);
			preguntas.add(pregunta(n + 1, v, BarajadorOpciones.barajar(v.getOpciones())));
		}
		List<String> cabecera = new ArrayList<>();
		cabecera.add(datos(null, p.getDuracionMinutos()) + " · " + preguntas.size() + " preguntas");
		if (p.getDescripcion() != null) {
			cabecera.add(p.getDescripcion());
		}
		return GeneradorPdfExamen.paquete(new Cuaderno(p.getTitulo(), cabecera, List.of(puntuacion(p)),
				List.of(new SeccionCuaderno(null, null, preguntas))));
	}

	private static PreguntaCuaderno pregunta(int numero, PreguntaVersion v, List<OpcionRespuesta> opciones) {
		int correcta = -1;
		for (int i = 0; i < opciones.size(); i++) {
			if (opciones.get(i).isCorrecta()) {
				correcta = i;
			}
		}
		List<String> fundamentos = v.getFundamentos().stream()
				.map(f -> f.getNorma().getTitulo() + (f.getArticulo() == null ? "" : ", " + f.getArticulo())
						+ (f.getUrl() == null ? "" : " (" + f.getUrl() + ")"))
				.toList();
		return new PreguntaCuaderno(numero, v.getPregunta().getTipo().name(), v.getEnunciado(),
				opciones.stream().map(OpcionRespuesta::getTexto).toList(), correcta, v.getExplicacion(), fundamentos,
				avisoObsoleta(v.getPregunta()));
	}

	/**
	 * @param p pregunta
	 * @return aviso de normativa no vigente, o {@code null} si no está obsoleta
	 */
	static String avisoObsoleta(es.oposiciones.pregunta.Pregunta p) {
		if (!p.isObsoleta()) {
			return null;
		}
		return "Normativa no vigente: la respuesta corresponde a la normativa de la fecha del examen y hoy puede no ser válida."
				+ (p.getMotivoObsoleta() == null ? "" : " " + p.getMotivoObsoleta());
	}

	private static String datos(String fecha, Integer minutos) {
		List<String> partes = new ArrayList<>();
		if (fecha != null) {
			partes.add("Fecha: " + fecha);
		}
		partes.add(minutos == null ? "Sin límite de tiempo" : "Duración: " + minutos + " minutos");
		return String.join(" · ", partes);
	}

	private static String puntuacion(ConfiguracionPuntuacion c) {
		return "Puntuación: acierto +" + numero(c.getPuntosAcierto()) + "; error -" + numero(c.getPuntosFallo())
				+ "; en blanco -" + numero(c.getPuntosBlanco()) + ".";
	}

	private static String numero(BigDecimal valor) {
		return valor.stripTrailingZeros().toPlainString().replace('.', ',');
	}
}
