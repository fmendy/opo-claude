package es.oposiciones.empresa;

import java.util.Locale;
import java.util.regex.Pattern;

import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Normaliza y valida identificadores fiscales españoles: NIF de persona física (DNI), NIE y
 * CIF/NIF de persona jurídica, con su carácter de control.
 */
public final class IdentificadorFiscal {

	private static final String LETRAS_DNI = "TRWAGMYFPDXBNJZSQVHLCKE";
	private static final String LETRAS_CIF = "JABCDEFGHI";
	private static final Pattern DNI = Pattern.compile("\\d{8}[A-Z]");
	private static final Pattern NIE = Pattern.compile("[XYZ]\\d{7}[A-Z]");
	private static final Pattern CIF = Pattern.compile("[ABCDEFGHJNPQRSUVW]\\d{7}[0-9A-J]");

	private IdentificadorFiscal() {
	}

	/**
	 * @param texto identificador tal y como lo escribe el usuario
	 * @return identificador en mayúsculas, sin espacios, puntos ni guiones
	 * @throws ErrorNegocio 422 {@code identificador-fiscal-invalido} si no es válido
	 */
	public static String exigir(String texto) {
		String id = texto == null ? "" : texto.replaceAll("[\\s.\\-]", "").toUpperCase(Locale.ROOT);
		if (!valido(id)) {
			throw ErrorNegocio.reglaIncumplida("identificador-fiscal-invalido",
					"El NIF, NIE o CIF no es válido. Revisa las letras y los números.");
		}
		return id;
	}

	/**
	 * @param id identificador ya normalizado
	 * @return si su formato y su carácter de control son correctos
	 */
	static boolean valido(String id) {
		if (DNI.matcher(id).matches()) {
			return letraDni(Integer.parseInt(id.substring(0, 8))) == id.charAt(8);
		}
		if (NIE.matcher(id).matches()) {
			int numero = Integer.parseInt("XYZ".indexOf(id.charAt(0)) + id.substring(1, 8));
			return letraDni(numero) == id.charAt(8);
		}
		if (CIF.matcher(id).matches()) {
			return cifValido(id);
		}
		return false;
	}

	private static char letraDni(int numero) {
		return LETRAS_DNI.charAt(numero % 23);
	}

	private static boolean cifValido(String id) {
		int suma = 0;
		for (int i = 0; i < 7; i++) {
			int d = id.charAt(i + 1) - '0';
			if (i % 2 == 0) {
				int doble = d * 2;
				suma += doble / 10 + doble % 10;
			} else {
				suma += d;
			}
		}
		int control = (10 - suma % 10) % 10;
		char tipo = id.charAt(0);
		char real = id.charAt(8);
		boolean soloLetra = "NPQRSW".indexOf(tipo) >= 0;
		boolean soloDigito = "ABEH".indexOf(tipo) >= 0;
		if (Character.isDigit(real)) {
			return !soloLetra && real - '0' == control;
		}
		return !soloDigito && real == LETRAS_CIF.charAt(control);
	}
}
