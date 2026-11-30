package edu.icesi.smartgrid.ami.comun;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Token firmado con HMAC-SHA256. C11 lo emite; C1 solo comprueba la firma y el vencimiento. */
public record TokenSesion(String id, String usuario, String rol, String alcance, long expira) {

    public String firmar(String secreto) {
        String cuerpo = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(Json.escribir(this).getBytes(StandardCharsets.UTF_8));
        return cuerpo + '.' + firma(cuerpo, secreto);
    }

    public static TokenSesion verificar(String token, String secreto) {
        if (token == null || token.length() > 2048) throw new SecurityException("Token invalido");
        int punto = token.indexOf('.');
        if (punto < 1) throw new SecurityException("Token invalido");
        String cuerpo = token.substring(0, punto);
        if (!MessageDigest.isEqual(firma(cuerpo, secreto).getBytes(StandardCharsets.US_ASCII),
                token.substring(punto + 1).getBytes(StandardCharsets.US_ASCII)))
            throw new SecurityException("Firma invalida");
        try {
            var sesion = Json.MAPPER.readValue(Base64.getUrlDecoder().decode(cuerpo), TokenSesion.class);
            if (sesion.expira() < System.currentTimeMillis() / 1000) throw new SecurityException("Sesion vencida");
            return sesion;
        } catch (IOException | IllegalArgumentException e) { throw new SecurityException("Token invalido"); }
    }

    private static String firma(String cuerpo, String secreto) {
        if (secreto == null || secreto.length() < 16)
            throw new IllegalStateException("El secreto de sesiones necesita minimo 16 caracteres");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(cuerpo.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
}
