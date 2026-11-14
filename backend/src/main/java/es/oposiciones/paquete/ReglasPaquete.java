package es.oposiciones.paquete;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.paquete.FormatoPaquete.Oposicion;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import es.oposiciones.paquete.FormatoPaquete.Plantilla;
import es.oposiciones.paquete.FormatoPaquete.Pregunta;
import es.oposiciones.paquete.FormatoPaquete.Regla;
import es.oposiciones.pregunta.NormalizadorPregunta;

/**
 * Reglas de un paquete que se comprueban sin la base de datos y comparten la vista previa y la
 * aplicación: las referencias se resuelven dentro del propio paquete (la norma de una pregunta
 * está en {@code normas}, sus categorías en {@code categorias} y sus temas en el temario de una
 * oposición del paquete) y el contenido cumple las reglas básicas del alta de preguntas. El
 * servicio de preguntas vuelve a validarlo todo al aplicar.
 */
final class ReglasPaquete {

	/** Igual que en {@code ServicioPregunta}. */
	static final int MIN_OPCIONES = 2;
	static final int MAX_OPCIONES = 6;
	/** Igual que en el cargador: los temas que pasen de aquí no se asignan. */
	static final int MAXIMO_TEMAS_POR_PREGUNTA = 20;

	private final Set<String> normas = new HashSet<>();
	private final Set<String> categorias = new HashSet<>();
	private final Map<String, Integer> temasPorOposicion = new HashMap<>();

	ReglasPaquete(Paquete paquete) {
		paquete.normas().forEach(n -> normas.add(n.clave()));
		paquete.categorias().forEach(c -> categorias.add(c.nombre()));
		for (Oposicion o : paquete.oposiciones()) {
			temasPorOposicion.put(o.clave(), o.temario() == null ? 0 : o.temario().size());
		}
	}

	/**
	 * @param p pregunta del paquete
	 * @return problemas que impiden aplicarla (vacío si ninguno)
	 */
	List<String> problemas(Pregunta p) {
		List<String> problemas = new ArrayList<>();
		if (p.norma() != null && !normas.contains(p.norma())) {
			problemas.add("La norma «" + p.norma() + "» no está en la lista de normas del paquete.");
		}
		for (String c : p.categorias()) {
			if (!categorias.contains(c)) {
				problemas.add("La categoría «" + c + "» no está en la lista de categorías del paquete.");
			}
		}
		for (List<Object> t : p.temas()) {
			String error = problemaTema(t);
			if (error != null) {
				problemas.add(error);
			}
		}
		String tipo = p.tipo() == null ? "TEST" : p.tipo();
		int longitud = p.enunciado() == null ? 0 : p.enunciado().strip().length();
		if (longitud < 10 || longitud > 4000) {
			problemas.add("El enunciado debe tener entre 10 y 4000 caracteres.");
		}
		if (p.explicacion() != null && p.explicacion().length() > 8000) {
			problemas.add("La explicación no puede pasar de 8000 caracteres.");
		}
		if ("TEST".equals(tipo)) {
			if (p.opciones().size() < MIN_OPCIONES || p.opciones().size() > MAX_OPCIONES) {
				problemas.add("Una pregunta test debe tener entre " + MIN_OPCIONES + " y " + MAX_OPCIONES + " opciones.");
			}
			int correcta = p.correcta() == null ? 0 : p.correcta();
			if (correcta < 0 || correcta >= p.opciones().size()) {
				problemas.add("La respuesta correcta (" + correcta + ") no es ninguna de las opciones.");
			}
			Set<String> vistas = new HashSet<>();
			for (String o : p.opciones()) {
				if (o == null || o.isBlank()) {
					problemas.add("Hay una opción vacía.");
				} else if (!vistas.add(NormalizadorPregunta.normalizar(o))) {
					problemas.add("Hay dos opciones con el mismo texto.");
				}
			}
		}
		try {
			TextoSeguro.exigir(p.enunciado(), "enunciado");
			TextoSeguro.exigir(p.explicacion(), "explicacion");
			p.opciones().forEach(o -> TextoSeguro.exigir(o, "opciones"));
		} catch (ErrorNegocio e) {
			problemas.add(e.getMessage());
		}
		return problemas;
	}

	/**
	 * @param p plantilla del paquete
	 * @return problemas de sus reglas
	 */
	List<String> problemas(Plantilla p) {
		List<String> problemas = new ArrayList<>();
		if (p.reglas() == null || p.reglas().isEmpty()) {
			problemas.add("La plantilla no tiene reglas.");
			return problemas;
		}
		for (Regla r : p.reglas()) {
			int indicadas = (r.categoria() == null ? 0 : 1) + (r.tema() == null ? 0 : 1) + (r.oposicion() == null ? 0 : 1);
			if (indicadas != 1) {
				problemas.add("Cada regla indica exactamente una categoría, un tema o una oposición.");
			} else if (r.categoria() != null && !categorias.contains(r.categoria())) {
				problemas.add("La categoría «" + r.categoria() + "» no está en la lista de categorías del paquete.");
			} else if (r.oposicion() != null && !temasPorOposicion.containsKey(r.oposicion())) {
				problemas.add("La oposición «" + r.oposicion() + "» no está en el paquete.");
			} else if (r.tema() != null && problemaTema(r.tema()) != null) {
				problemas.add(problemaTema(r.tema()));
			}
		}
		return problemas;
	}

	private String problemaTema(List<Object> t) {
		if (t == null || t.size() != 2 || !(t.get(1) instanceof Number n)) {
			return "Un tema se indica como [claveOposicion, índice].";
		}
		Integer temas = temasPorOposicion.get(String.valueOf(t.get(0)));
		if (temas == null) {
			return "La oposición «" + t.get(0) + "» de un tema no está en el paquete.";
		}
		if (n.intValue() < 0 || n.intValue() >= temas) {
			return "El tema " + n.intValue() + " no existe en el temario de «" + t.get(0) + "» (tiene " + temas + ").";
		}
		return null;
	}
}
