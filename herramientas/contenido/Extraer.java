import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/** Extrae el texto de un PDF, página a página, a un fichero UTF-8. */
public class Extraer {
	public static void main(String[] args) throws Exception {
		PdfReader lector = new PdfReader(args[0]);
		PdfTextExtractor extractor = new PdfTextExtractor(lector);
		int n = lector.getNumberOfPages();
		try (Writer w = new OutputStreamWriter(new FileOutputStream(args[1]), StandardCharsets.UTF_8)) {
			for (int p = 1; p <= n; p++) {
				String t;
				try {
					t = extractor.getTextFromPage(p);
				} catch (Exception e) {
					t = "[error: " + e.getMessage() + "]";
				}
				w.write("\n===== PAGINA " + p + " =====\n");
				w.write(t);
			}
		}
		System.out.println("paginas " + n);
	}
}
