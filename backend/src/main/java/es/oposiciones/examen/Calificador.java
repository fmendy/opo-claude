package es.oposiciones.examen;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import es.oposiciones.examen.IntentoDtos.Resultado;
import es.oposiciones.examen.IntentoDtos.ResultadoSeccion;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.PreguntaVersion;

/**
 * Calificación de un examen, común a los intentos guardados y a los anónimos (plan §2):
 * cuentan las secciones obligatorias, las preguntas sin sección y los supuestos elegidos.
 * Si el usuario no eligió supuesto, se evalúan los que más preguntas respondidas tienen
 * (a igualdad, el primero), igual que haría un tribunal con el que se ha contestado. Cada
 * sección puntúa con su propia configuración si la tiene ({@link SeccionExamen#puntuacion});
 * la nota es la suma de las de cada sección y de las preguntas sin sección.
 */
final class Calificador {

	private Calificador() {
	}

	/**
	 * @param seccion sección ({@code null} = sin sección, siempre evaluada)
	 * @param version versión mostrada
	 * @param elegida opción elegida ({@code null} = en blanco)
	 */
	record Item(SeccionExamen seccion, PreguntaVersion version, Long elegida) {
	}

	/**
	 * @param resultado nota y desglose
	 * @param evaluadas secciones optativas evaluadas
	 * @param aciertos  por pregunta: acierto, fallo/blanco ({@code false}) o no evaluada ({@code null})
	 */
	record Calificacion(Resultado resultado, Set<Long> evaluadas, List<Boolean> aciertos) {
	}

	/**
	 * @param secciones  secciones del examen
	 * @param aResolver  supuestos optativos que hay que resolver
	 * @param elegidas   optativas elegidas por el usuario
	 * @param items      preguntas con su respuesta
	 * @param puntuacion puntos por acierto, fallo y blanco
	 * @param tiempoSeg  segundos empleados (o {@code null})
	 * @param notaMinima nota mínima del ejercicio completo (o {@code null})
	 * @return calificación, con la comparación con las notas mínimas publicadas si las hay
	 */
	static Calificacion calificar(List<SeccionExamen> secciones, Integer aResolver, Set<Long> elegidas,
			List<Item> items, ConfiguracionPuntuacion puntuacion, Integer tiempoSeg, BigDecimal notaMinima) {
		Set<Long> optativas = optativasEvaluadas(secciones, aResolver, elegidas, items);
		Map<Long, int[]> porSeccion = new HashMap<>();
		int aciertos = 0;
		int fallos = 0;
		int blancos = 0;
		int[] sinSeccion = new int[3];
		BigDecimal maxima = BigDecimal.ZERO;
		List<Boolean> resultado = new ArrayList<>();
		for (Item i : items) {
			boolean evaluada = i.seccion() == null || i.seccion().isObligatorio() || optativas.contains(i.seccion().getId());
			if (!evaluada || i.version().getPregunta().getTipo() == TipoPregunta.DESARROLLO) {
				resultado.add(null);
				continue;
			}
			int[] cuenta = i.seccion() == null ? sinSeccion : porSeccion.computeIfAbsent(i.seccion().getId(), s -> new int[3]);
			maxima = maxima.add((i.seccion() == null ? puntuacion : i.seccion().puntuacion(puntuacion)).getPuntosAcierto());
			if (i.elegida() == null) {
				blancos++;
				cuenta[2]++;
				resultado.add(false);
			} else if (i.version().opcionCorrecta().getId().equals(i.elegida())) {
				aciertos++;
				cuenta[0]++;
				resultado.add(true);
			} else {
				fallos++;
				cuenta[1]++;
				resultado.add(false);
			}
		}
		List<ResultadoSeccion> desglose = secciones.stream().map(s -> {
			int[] c = porSeccion.getOrDefault(s.getId(), new int[3]);
			boolean evaluada = s.isObligatorio() || optativas.contains(s.getId());
			BigDecimal notaSeccion = evaluada ? s.puntuacion(puntuacion).nota(c[0], c[1], c[2]) : null;
			Boolean superada = notaSeccion == null || s.getNotaMinima() == null ? null
					: alcanza(notaSeccion, s.getNotaMinima());
			return new ResultadoSeccion(s.getId(), s.getTitulo(), evaluada, c[0], c[1], c[2], notaSeccion,
					s.getNotaMinima(), superada);
		}).toList();
		BigDecimal nota = puntuacion.nota(sinSeccion[0], sinSeccion[1], sinSeccion[2]);
		for (ResultadoSeccion r : desglose) {
			if (r.nota() != null) {
				nota = nota.add(r.nota());
			}
		}
		return new Calificacion(new Resultado(aciertos, fallos, blancos, nota.setScale(4, RoundingMode.HALF_UP),
				maxima.setScale(4, RoundingMode.HALF_UP), tiempoSeg, desglose, notaMinima,
				superado(nota, notaMinima, desglose)), optativas, resultado);
	}

	/**
	 * Supera el ejercicio quien alcanza la nota mínima del conjunto y la de cada parte evaluada que la
	 * tenga; sin ninguna nota mínima publicada no se puede saber ({@code null}).
	 */
	private static Boolean superado(BigDecimal nota, BigDecimal notaMinima, List<ResultadoSeccion> secciones) {
		List<ResultadoSeccion> conMinima = secciones.stream().filter(s -> s.superada() != null).toList();
		if (notaMinima == null && conMinima.isEmpty()) {
			return null;
		}
		return (notaMinima == null || alcanza(nota, notaMinima))
				&& conMinima.stream().allMatch(ResultadoSeccion::superada);
	}

	/** Las notas mínimas se publican con dos decimales: se compara la nota redondeada igual (31,6667 alcanza 31,67). */
	private static boolean alcanza(BigDecimal nota, BigDecimal minima) {
		return nota.setScale(2, RoundingMode.HALF_UP).compareTo(minima) >= 0;
	}

	private static Set<Long> optativasEvaluadas(List<SeccionExamen> secciones, Integer aResolver, Set<Long> elegidas,
			List<Item> items) {
		List<SeccionExamen> optativas = secciones.stream().filter(s -> !s.isObligatorio()).toList();
		Set<Long> resultado = new LinkedHashSet<>();
		if (optativas.isEmpty()) {
			return resultado;
		}
		int cuantas = aResolver == null ? 1 : aResolver;
		optativas.stream().map(SeccionExamen::getId).filter(elegidas::contains).limit(cuantas).forEach(resultado::add);
		if (resultado.size() < cuantas) {
			Map<Long, Long> respondidas = new HashMap<>();
			for (Item i : items) {
				if (i.seccion() != null && i.elegida() != null) {
					respondidas.merge(i.seccion().getId(), 1L, Long::sum);
				}
			}
			optativas.stream().filter(s -> !resultado.contains(s.getId()))
					.sorted(Comparator.comparing((SeccionExamen s) -> -respondidas.getOrDefault(s.getId(), 0L))
							.thenComparing(SeccionExamen::getNumero))
					.limit(cuantas - resultado.size()).forEach(s -> resultado.add(s.getId()));
		}
		return resultado;
	}
}
