package edu.icesi.smartgrid.ami.comun;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * Cliente HTTPS/REST entre servidores. Si se indica el certificado de la autoridad interna (AMI_CA)
 * se confia en el, verificando igual el nombre del servidor.
 */
public final class ClienteRest {
    public record Respuesta(int codigo, String cuerpo) { }

    private final String base;
    private final String rutaCa;
    private HttpClient cliente;

    public ClienteRest(String base, String rutaCa) {
        this.base = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        this.rutaCa = rutaCa == null ? "" : rutaCa;
    }

    private synchronized HttpClient cliente() throws IOException {
        if (cliente != null) return cliente;
        var constructor = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).version(HttpClient.Version.HTTP_1_1);
        if (!rutaCa.isEmpty()) {
            try (var entrada = Files.newInputStream(Path.of(rutaCa))) {
                var almacen = KeyStore.getInstance(KeyStore.getDefaultType());
                almacen.load(null, null);
                almacen.setCertificateEntry("ca-interna", CertificateFactory.getInstance("X.509").generateCertificate(entrada));
                var confianza = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                confianza.init(almacen);
                var tls = SSLContext.getInstance("TLS");
                tls.init(null, confianza.getTrustManagers(), null);
                constructor.sslContext(tls);
            } catch (GeneralSecurityException e) { throw new IOException("Certificado de la CA invalido", e); }
        }
        cliente = constructor.build();
        return cliente;
    }

    public Respuesta get(String ruta, String token) throws IOException, InterruptedException {
        var peticion = HttpRequest.newBuilder(URI.create(base + ruta)).timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + token).build();
        var r = cliente().send(peticion, HttpResponse.BodyHandlers.ofString());
        return new Respuesta(r.statusCode(), r.body());
    }
}
