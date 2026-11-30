package es.oposiciones.paquete;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import es.oposiciones.contenido.ServicioImagenes;
import es.oposiciones.oposicion.ConvocatoriaDtos.DatoPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.EnlacePeticion;
import es.oposiciones.pregunta.NormalizadorPregunta;

/**
 * Formato de un paquete de contenido: el mismo JSON que {@code demo/datos-demostracion.json}.
 * Las referencias no usan ids de la base de datos, así que un paquete vale en cualquier
 * instalación: normas por su clave del paquete, categorías por nombre, temas como
 * {@code [claveOposicion, índiceEnSuTemario]} y oposiciones por su clave. Cada pregunta lleva una
 * clave estable que la identifica (tabla {@code clave_contenido}).
 */
public final class FormatoPaquete {

	private FormatoPaquete() {
	}

	/** El paquete completo; las listas que falten se tratan como vacías. */
	public record Paquete(List<Norma> normas, List<Categoria> categorias, List<Oposicion> oposiciones,
			List<Pregunta> preguntas, List<Examen> examenes, List<Plantilla> plantillas, List<Imagen> imagenes) {

		/** Sin imágenes. */
		public Paquete(List<Norma> normas, List<Categoria> categorias, List<Oposicion> oposiciones,
				List<Pregunta> preguntas, List<Examen> examenes, List<Plantilla> plantillas) {
			this(normas, categorias, oposiciones, preguntas, examenes, plantillas, List.of());
		}

		/** Con las listas que falten como vacías. */
		public Paquete {
			imagenes = imagenes == null ? List.of() : imagenes;
			normas = normas == null ? List.of() : normas;
			categorias = categorias == null ? List.of() : categorias;
			oposiciones = oposiciones == null ? List.of() : oposiciones;
			preguntas = preguntas == null ? List.of() : preguntas;
			examenes = examenes == null ? List.of() : examenes;
			plantillas = plantillas == null ? List.of() : plantillas;
		}
	}

	/**
	 * Imagen que citan los enunciados de las secciones con {@code ![texto](imagen:clave)}: clave estable,
	 * tipo MIME, texto alternativo y contenido en Base64.
	 */
	public record Imagen(String clave, String tipo, String texto, String datos) {

		/** @return el contenido decodificado */
		public byte[] bytes() {
			return java.util.Base64.getDecoder().decode(datos);
		}
	}

	/** Plantilla pública aleatoria: cada intento sortea sus preguntas según las reglas. */
	public record Plantilla(String titulo, String descripcion, Integer duracionMinutos, BigDecimal puntosAcierto,
			BigDecimal puntosFallo, BigDecimal puntosBlanco, List<Regla> reglas) {
	}

	/** Exactamente uno de categoría (por nombre), tema ({@code [clave, índice]}) u oposición (por clave). */
	public record Regla(String categoria, List<Object> tema, String oposicion, int numPreguntas) {
	}

	/** Norma citada; {@code clave} es la que usan las preguntas del paquete. */
	public record Norma(String clave, String titulo, String boe, String url) {
	}

	/** Categoría global, con los temas que agrupa. */
	public record Categoria(String nombre, String descripcion, List<List<Object>> temas) {
	}

	/**
	 * Oposición con su temario base (en orden) y sus convocatorias: {@code convocatorias} o, en los
	 * paquetes anteriores, una sola {@code convocatoria}.
	 */
	public record Oposicion(String clave, String titulo, String nivel, String descripcion, List<Tema> temario,
			Convocatoria convocatoria, List<Convocatoria> convocatorias) {

		/** @return las convocatorias del paquete (la lista o la única), en orden */
		public List<Convocatoria> todasLasConvocatorias() {
			if (convocatorias != null && !convocatorias.isEmpty()) {
				return convocatorias;
			}
			return convocatoria == null ? List.of() : List.of(convocatoria);
		}

		/**
		 * @param titulo título de la convocatoria; {@code null}, la primera
		 * @return la convocatoria con ese título
		 */
		public Optional<Convocatoria> convocatoria(String titulo) {
			List<Convocatoria> todas = todasLasConvocatorias();
			if (titulo == null) {
				return todas.stream().findFirst();
			}
			return todas.stream().filter(c -> titulo.equals(c.titulo())).findFirst();
		}
	}

	/**
	 * Tema del programa oficial de una convocatoria: bloque, número y título tal como se publican y
	 * {@code temas}, los índices de los temas del temario base que lo cubren (opcional).
	 */
	public record TemaPrograma(String bloque, String numero, String titulo, List<Integer> temas) {
	}

	/** Tema; en la base de datos se guardan el título, la descripción y la posición en el temario. */
	public record Tema(String bloque, int numero, String titulo, String descripcion) {
	}

	/**
	 * Convocatoria de la oposición, identificada por su título. {@code temas} son los índices de los
	 * temas del temario base en el orden de su programa (el número oficial es la posición + 1); si
	 * falta, es el temario base completo. {@code programa} es el programa oficial tal como se publica,
	 * cuando no coincide con el temario base (promoción interna); si falta, no tiene.
	 */
	public record Convocatoria(String titulo, LocalDate fecha, String enlaceBoe, Integer plazas,
			Integer plazasDiscapacidad, Boolean promocionInterna, List<EnlacePeticion> enlaces, List<DatoPeticion> datos,
			List<Integer> temas, List<TemaPrograma> programa, LocalDate inicioSolicitud, LocalDate finSolicitud) {

		/**
		 * @param temario temas del temario base
		 * @return índices de los temas de esta convocatoria, en orden
		 */
		public List<Integer> indicesTemas(int temario) {
			return temas == null ? java.util.stream.IntStream.range(0, temario).boxed().toList() : temas;
		}
	}

	/**
	 * Pregunta: en las de test la correcta es la de índice {@code correcta} (la primera si falta). Las
	 * del banco se barajan al mostrarlas; las de examen oficial conservan el orden del cuestionario.
	 */
	public record Pregunta(String clave, String tipo, String enunciado, List<String> opciones, Integer correcta,
			String explicacion, String norma, String articulo, String url, String origen, String detalleOrigen,
			List<String> categorias, List<List<Object>> temas, Boolean soloEnExamen) {

		/** Con las listas que falten como vacías. */
		public Pregunta {
			opciones = opciones == null ? List.of() : opciones;
			categorias = categorias == null ? List.of() : categorias;
			temas = temas == null ? List.of() : temas;
		}
	}

	/**
	 * Examen oficial de una convocatoria de su oposición ({@code convocatoria}: su título; si falta,
	 * la primera); las reservas van al banco.
	 */
	public record Examen(String oposicion, String convocatoria, String titulo, String descripcion, String tipo, LocalDate fecha,
			Integer duracionMinutos, BigDecimal puntosAcierto, BigDecimal puntosFallo, BigDecimal puntosBlanco,
			Integer supuestosAResolver, String enlaceCuestionario, String enlacePlantilla, List<Seccion> secciones,
			List<Pregunta> reservas, BigDecimal notaMinima) {

		/** Con las listas que falten como vacías. */
		public Examen {
			secciones = secciones == null ? List.of() : secciones;
			reservas = reservas == null ? List.of() : reservas;
		}
	}

	/**
	 * Parte, supuesto o tabla de datos de un examen, con sus preguntas en orden y, si puntúa distinto
	 * que el resto del examen, su puntuación propia (lo que falte, la del examen).
	 */
	public record Seccion(String titulo, String enunciado, Boolean obligatorio, List<PreguntaNumerada> preguntas,
			BigDecimal puntosAcierto, BigDecimal puntosFallo, BigDecimal puntosBlanco, BigDecimal notaMinima) {

		/** Con las listas que falten como vacías. */
		public Seccion {
			preguntas = preguntas == null ? List.of() : preguntas;
		}
	}

	/** Pregunta de examen con su número en el cuestionario original (p. ej. «R1 (anulada la 13)»). */
	public record PreguntaNumerada(String numeroOriginal, Pregunta pregunta) {
	}

	/**
	 * Comprueba la estructura que el cargador necesita para no confundir elementos:
	 * <ul>
	 * <li>oposiciones con clave y título, sin claves repetidas; sus convocatorias, con título no
	 * repetido y temas del temario base;</li>
	 * <li>cada pregunta (del banco, de un examen o de reserva) tiene clave; si una clave se repite,
	 * la entrada es idéntica (la misma pregunta usada en dos sitios), y dos claves distintas no
	 * tienen el mismo contenido (serían la misma pregunta en la base de datos).</li>
	 * </ul>
	 *
	 * @param paquete paquete leído
	 * @throws IllegalArgumentException con el primer problema
	 */
	public static void comprobar(Paquete paquete) {
		Set<String> imagenes = new HashSet<>();
		for (Imagen i : paquete.imagenes()) {
			if (i.clave() == null || !ServicioImagenes.CLAVE.matcher(i.clave()).matches() || !imagenes.add(i.clave())) {
				throw new IllegalArgumentException("Clave de imagen no válida o repetida: " + i.clave());
			}
			if (!ServicioImagenes.TIPOS.contains(i.tipo()) || vacio(i.texto()) || i.texto().length() > 5000 || vacio(i.datos())) {
				throw new IllegalArgumentException("La imagen " + i.clave() + " necesita tipo (PNG, JPEG o WebP), texto (hasta 5000 caracteres) y datos");
			}
			byte[] datos;
			try {
				datos = i.bytes();
			} catch (IllegalArgumentException e) {
				throw new IllegalArgumentException("Los datos de la imagen " + i.clave() + " no están en Base64", e);
			}
			if (datos.length > ServicioImagenes.MAXIMO) {
				throw new IllegalArgumentException("La imagen " + i.clave() + " supera los 2 MB");
			}
		}
		Set<String> oposiciones = new HashSet<>();
		for (Oposicion o : paquete.oposiciones()) {
			if (vacio(o.clave()) || vacio(o.titulo())) {
				throw new IllegalArgumentException("Hay una oposición sin clave o sin título");
			}
			if (!oposiciones.add(o.clave())) {
				throw new IllegalArgumentException("La clave de oposición " + o.clave() + " está repetida");
			}
			int temario = o.temario() == null ? 0 : o.temario().size();
			Set<String> titulos = new HashSet<>();
			for (Convocatoria c : o.todasLasConvocatorias()) {
				if (vacio(c.titulo()) || !titulos.add(c.titulo())) {
					throw new IllegalArgumentException("La oposición " + o.clave() + " tiene una convocatoria sin título o repetida");
				}
				List<Integer> indices = c.indicesTemas(temario);
				if (indices.stream().anyMatch(i -> i == null || i < 0 || i >= temario)
						|| new HashSet<>(indices).size() != indices.size()) {
					throw new IllegalArgumentException("La convocatoria «" + c.titulo() + "» de " + o.clave()
							+ " remite a temas que no existen o repetidos");
				}
			}
		}
		Map<String, Pregunta> porClave = new HashMap<>();
		Map<String, String> clavePorHash = new HashMap<>();
		for (Pregunta p : todas(paquete)) {
			if (vacio(p.clave())) {
				throw new IllegalArgumentException("Pregunta sin clave: " + p.enunciado());
			}
			if (vacio(p.enunciado())) {
				throw new IllegalArgumentException("La pregunta " + p.clave() + " no tiene enunciado");
			}
			Pregunta anterior = porClave.putIfAbsent(p.clave(), p);
			if (anterior != null && !anterior.equals(p)) {
				throw new IllegalArgumentException("La clave " + p.clave() + " tiene dos preguntas distintas");
			}
			String otra = clavePorHash.putIfAbsent(NormalizadorPregunta.hash(p.enunciado(), p.opciones()), p.clave());
			if (otra != null && !otra.equals(p.clave())) {
				throw new IllegalArgumentException("Las claves " + otra + " y " + p.clave() + " tienen el mismo contenido");
			}
		}
	}

	/**
	 * @param paquete paquete
	 * @return todas las preguntas: banco, exámenes y reservas (las repetidas, tantas veces como aparecen)
	 */
	public static List<Pregunta> todas(Paquete paquete) {
		List<Pregunta> todas = new ArrayList<>(paquete.preguntas());
		for (Examen e : paquete.examenes()) {
			e.secciones().forEach(s -> s.preguntas().forEach(pn -> todas.add(pn.pregunta())));
			todas.addAll(e.reservas());
		}
		return todas;
	}

	private static boolean vacio(String texto) {
		return texto == null || texto.isBlank();
	}
}
