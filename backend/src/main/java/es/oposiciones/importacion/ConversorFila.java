package es.oposiciones.importacion;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.importacion.ImportacionDtos.Incidencia;
import es.oposiciones.importacion.LectorCsv.Fila;
import es.oposiciones.pregunta.NormalizadorPregunta;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoPeticion;
import es.oposiciones.pregunta.PreguntaDtos.OpcionPeticion;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaPeticion;

/**
 * Convierte una fila del CSV en la petición de alta de una pregunta, comprobando el formato
 * de cada columna para poder señalarla. Las reglas de negocio (temas y categorías
 * existentes, una sola correcta, opciones repetidas...) las aplica después
 * {@code ServicioPregunta.validar}, las mismas que en el alta manual.
 */
final class ConversorFila {

	private static final int MIN_ENUNCIADO = 10;
	private static final int MAX_ENUNCIADO = 4000;
	private static final int MAX_OPCION = 1000;
	private static final int MAX_EXPLICACION = 8000;
	private static final int MAX_DETALLE = 500;
	private static final int MAX_ARTICULO = 100;
	private static final int MAX_IDS = 20;
	private static final int MAX_OPCIONES = 6;

	/**
	 * @param peticion petición, o {@code null} si hay errores
	 * @param errores  errores de formato (bloqueantes)
	 */
	record Conversion(PreguntaPeticion peticion, List<Incidencia> errores) {
	}

	private ConversorFila() {
	}

	/**
	 * @param fila fila leída
	 * @return petición o errores
	 */
	static Conversion convertir(Fila fila) {
		List<Incidencia> errores = new ArrayList<>();
		int n = fila.numero();
		if (!fila.consistente()) {
			errores.add(error(n, null, "La fila no tiene el mismo número de columnas que la cabecera. "
					+ "Revisa que los textos con «;» o saltos de línea vayan entre comillas dobles."));
			return new Conversion(null, errores);
		}
		// Excel, Aiken o GIFT que no se pudo traducir (tipo de pregunta no admitido...)
		String errorFormato = fila.valor(FormatosImportacion.ERROR_FORMATO);
		if (!errorFormato.isEmpty()) {
			errores.add(error(n, null, errorFormato));
			return new Conversion(null, errores);
		}

		String tipo = fila.valor("tipo").toUpperCase(Locale.ROOT);
		if (tipo.isEmpty()) {
			tipo = "TEST";
		} else if (!tipo.equals("TEST") && !tipo.equals("DESARROLLO")) {
			errores.add(error(n, "tipo", "El tipo debe ser TEST o DESARROLLO."));
		}
		boolean desarrollo = tipo.equals("DESARROLLO");

		String enunciado = texto(fila, "enunciado", errores);
		if (enunciado == null) {
			errores.add(error(n, "enunciado", "El enunciado es obligatorio."));
		} else if (enunciado.length() < MIN_ENUNCIADO || enunciado.length() > MAX_ENUNCIADO) {
			errores.add(error(n, "enunciado",
					"El enunciado debe tener entre " + MIN_ENUNCIADO + " y " + MAX_ENUNCIADO + " caracteres."));
		}

		List<String> opciones = new ArrayList<>();
		int hueco = 0;
		for (int i = 1; i <= MAX_OPCIONES; i++) {
			String columna = "opcion_" + i;
			String o = texto(fila, columna, errores);
			if (o == null) {
				if (hueco == 0) {
					hueco = i;
				}
				continue;
			}
			if (hueco != 0) {
				errores.add(error(n, columna, "Falta la opción " + hueco + ": las opciones deben ir seguidas."));
				hueco = 0;
			}
			if (o.length() > MAX_OPCION) {
				errores.add(error(n, columna, "La opción supera los " + MAX_OPCION + " caracteres."));
			}
			opciones.add(o);
		}

		String correctaTexto = fila.valor("correcta");
		Integer correcta = null;
		if (desarrollo) {
			if (!opciones.isEmpty() || !correctaTexto.isEmpty()) {
				errores.add(error(n, "opcion_1", "Las preguntas de desarrollo no llevan opciones ni respuesta correcta."));
			}
		} else {
			if (opciones.size() < 2) {
				errores.add(error(n, "opcion_" + (opciones.size() + 1), "Una pregunta test necesita al menos 2 opciones."));
			}
			try {
				correcta = Integer.valueOf(correctaTexto);
				if (correcta < 1 || correcta > opciones.size()) {
					errores.add(error(n, "correcta", "La correcta debe ser un número entre 1 y " + opciones.size() + "."));
				}
			} catch (NumberFormatException e) {
				errores.add(error(n, "correcta", "Indica el número de la opción correcta (1 a 6)."));
			}
		}

		String explicacion = texto(fila, "explicacion", errores);
		if (explicacion != null && explicacion.length() > MAX_EXPLICACION) {
			errores.add(error(n, "explicacion", "La explicación supera los " + MAX_EXPLICACION + " caracteres."));
		}
		Set<Long> categorias = ids(fila, "categorias", errores);
		Set<Long> temas = ids(fila, "temas", errores);

		String origen = fila.valor("origen").toUpperCase(Locale.ROOT);
		if (!origen.isEmpty() && !Set.of("OFICIAL", "PROPIA", "ACADEMIA", "LIBRO", "OTRO").contains(origen)) {
			errores.add(error(n, "origen", "El origen debe ser OFICIAL, PROPIA, ACADEMIA, LIBRO u OTRO."));
		}
		String detalle = texto(fila, "detalle_origen", errores);
		if (detalle != null && detalle.length() > MAX_DETALLE) {
			errores.add(error(n, "detalle_origen", "El detalle del origen supera los " + MAX_DETALLE + " caracteres."));
		}

		List<FundamentoPeticion> fundamentos = new ArrayList<>();
		String norma = fila.valor("norma");
		String articulo = texto(fila, "articulo", errores);
		if (!norma.isEmpty()) {
			try {
				fundamentos.add(new FundamentoPeticion(Long.valueOf(norma), articulo, null));
			} catch (NumberFormatException e) {
				errores.add(error(n, "norma", "La norma debe ser su id numérico (ver el CSV de referencias)."));
			}
			if (articulo != null && articulo.length() > MAX_ARTICULO) {
				errores.add(error(n, "articulo", "El artículo supera los " + MAX_ARTICULO + " caracteres."));
			}
		} else if (articulo != null) {
			errores.add(error(n, "norma", "Indica la norma a la que pertenece el artículo."));
		}

		if (!errores.isEmpty()) {
			return new Conversion(null, errores);
		}
		List<OpcionPeticion> opcionesPeticion = new ArrayList<>();
		for (int i = 0; i < opciones.size(); i++) {
			String o = opciones.get(i);
			// "Ninguna/todas las anteriores" se muestran siempre al final al barajar
			opcionesPeticion.add(new OpcionPeticion(o, correcta != null && correcta == i + 1,
					NormalizadorPregunta.seRefiereAOtras(o)));
		}
		return new Conversion(new PreguntaPeticion(tipo, enunciado, explicacion, opcionesPeticion, categorias, temas,
				origen.isEmpty() ? null : origen, detalle, fundamentos, true, null, null, null, null), List.of());
	}

	/**
	 * Columna en la que se señala un error de negocio de {@code ServicioPregunta.validar}.
	 *
	 * @param e error
	 * @return columna o {@code null} si afecta a la fila entera
	 */
	static String columnaDe(ErrorNegocio e) {
		return switch (e.getCodigo()) {
			case "numero-opciones", "opciones-repetidas" -> "opcion_1";
			case "una-correcta" -> "correcta";
			case "categoria-inexistente" -> "categorias";
			case "tema-inexistente" -> "temas";
			case "recurso-no-encontrado" -> "norma";
			default -> null;
		};
	}

	/** Texto sin HTML, o {@code null} si la celda está vacía. */
	private static String texto(Fila fila, String columna, List<Incidencia> errores) {
		String valor = fila.valor(columna);
		if (valor.isEmpty()) {
			return null;
		}
		try {
			return TextoSeguro.exigir(valor, columna);
		} catch (ErrorNegocio e) {
			errores.add(error(fila.numero(), columna, "No se admite HTML; usa Markdown (por ejemplo **negrita**)."));
			// Se devuelve el valor para no añadir errores engañosos ("falta la opción") en la misma fila
			return valor;
		}
	}

	private static Set<Long> ids(Fila fila, String columna, List<Incidencia> errores) {
		String valor = fila.valor(columna);
		Set<Long> ids = new LinkedHashSet<>();
		if (valor.isEmpty()) {
			return ids;
		}
		for (String parte : valor.split("\\|")) {
			try {
				ids.add(Long.valueOf(parte.strip()));
			} catch (NumberFormatException e) {
				errores.add(error(fila.numero(), columna,
						"«" + parte.strip() + "» no es un id. Separa los ids con | (por ejemplo 3|7)."));
				return ids;
			}
		}
		if (ids.size() > MAX_IDS) {
			errores.add(error(fila.numero(), columna, "Como mucho " + MAX_IDS + " ids."));
		}
		return ids;
	}

	static Incidencia error(int fila, String columna, String mensaje) {
		return new Incidencia(fila, columna, mensaje, true, null);
	}
}
