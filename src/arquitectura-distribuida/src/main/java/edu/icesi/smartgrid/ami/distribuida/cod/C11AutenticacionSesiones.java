package edu.icesi.smartgrid.ami.distribuida.cod;

import edu.icesi.smartgrid.ami.comun.BaseDatos;
import edu.icesi.smartgrid.ami.comun.Sql;
import edu.icesi.smartgrid.ami.comun.TokenSesion;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** C11. Autenticacion y sesiones (R10): inicia, cierra y valida sesiones. */
public final class C11AutenticacionSesiones implements IAutenticacionSesiones, IValidacionSesionLocal {
    private static final int INTENTOS = 5;
    private static final long BLOQUEO_MS = 30_000;
    private static final long DURACION_S = 8 * 3600;   // un turno

    private final BaseDatos base;
    private final IConsultaCredenciales credenciales;   // C10
    private final IConsultaPermisos permisos;           // C10
    private final String secreto;
    private final Map<String, long[]> fallos = new ConcurrentHashMap<>();   // usuario -> {veces, ultimo}

    public C11AutenticacionSesiones(BaseDatos base, IConsultaCredenciales credenciales, IConsultaPermisos permisos,
            String secreto) {
        this.base = base;
        this.credenciales = credenciales;
        this.permisos = permisos;
        this.secreto = secreto;
    }

    @Override
    public Map<String, Object> iniciarSesion(String usuario, String clave) throws SQLException {
        if (usuario == null || clave == null || usuario.length() > 64 || clave.length() > 128)
            throw new SecurityException("Usuario o clave incorrectos");
        var f = fallos.get(usuario);
        if (f != null && f[0] >= INTENTOS && System.currentTimeMillis() - f[1] < BLOQUEO_MS)
            throw new SecurityException("Demasiados intentos, espera medio minuto");
        var c = credenciales.credencialDe(usuario);
        // se calcula el hash aunque el usuario no exista, para no revelar cuales existen
        String sal = c.map(Credencial::sal).orElse("AAAAAAAAAAAAAAAAAAAAAA==");
        byte[] calculado = C10GestorUsuariosRoles.hash(clave, sal).getBytes(StandardCharsets.US_ASCII);
        boolean correcta = c.isPresent() && c.get().activo()
                && MessageDigest.isEqual(calculado, c.get().hash().getBytes(StandardCharsets.US_ASCII));
        if (!correcta) {
            fallos.merge(usuario, new long[]{1, System.currentTimeMillis()}, (a, b) -> new long[]{a[0] + 1, b[1]});
            throw new SecurityException("Usuario o clave incorrectos");
        }
        fallos.remove(usuario);
        var u = c.get();
        var token = new TokenSesion(UUID.randomUUID().toString(), u.usuario(), u.rol(), u.alcance(),
                System.currentTimeMillis() / 1000 + DURACION_S);
        return Map.of("token", token.firmar(secreto), "usuario", u.usuario(), "nombre", u.nombre(), "rol", u.rol(),
                "permisos", permisos.permisosDe(u.rol()), "expira", token.expira());
    }

    @Override
    public void cerrarSesion(String token) throws SQLException {
        var sesion = validarSesion(token);
        try (var db = base.abrir()) {
            Sql.ejecutar(db, "INSERT INTO rel.sesiones_cerradas VALUES (?,?) ON CONFLICT DO NOTHING", sesion.id(), sesion.expira());
            Sql.ejecutar(db, "DELETE FROM rel.sesiones_cerradas WHERE expira < ?", System.currentTimeMillis() / 1000);
        }
    }

    @Override
    public TokenSesion validarSesion(String token) throws SQLException {
        var sesion = TokenSesion.verificar(token, secreto);
        try (var db = base.abrir()) {
            boolean vigente = Sql.consultar(db, "SELECT activo AND NOT EXISTS(SELECT 1 FROM rel.sesiones_cerradas WHERE id=?) "
                    + "FROM rel.usuarios WHERE usuario=?", r -> r.getBoolean(1), sesion.id(), sesion.usuario())
                    .stream().findFirst().orElse(false);
            if (!vigente) throw new SecurityException("La sesion ya no es valida");
        }
        return sesion;
    }
}
