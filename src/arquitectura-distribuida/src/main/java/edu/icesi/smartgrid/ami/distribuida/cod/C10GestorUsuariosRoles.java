package edu.icesi.smartgrid.ami.distribuida.cod;

import edu.icesi.smartgrid.ami.comun.BaseDatos;
import edu.icesi.smartgrid.ami.comun.DecodificadorR12;
import edu.icesi.smartgrid.ami.comun.ServidorHttp;
import edu.icesi.smartgrid.ami.comun.Sql;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** C10. Gestor de usuarios y roles (R3). Las claves se guardan con PBKDF2 y sal propia. */
public final class C10GestorUsuariosRoles implements IGestionUsuariosRoles, IConsultaPermisos, IConsultaCredenciales {
    static final Map<String, List<String>> ROLES_INICIALES = Map.of(
            "ADMINISTRADOR", List.of("usuarios.gestionar", "asignaciones.gestionar", "mapa.ver", "mapa.todo", "balances.ver"),
            "OPERADOR", List.of("mapa.ver", "balances.ver"),
            "ANALISTA", List.of("mapa.ver", "mapa.todo", "balances.ver", "balances.calcular"),
            "DESPACHADOR", List.of("mapa.ver", "mapa.todo"),
            "CUADRILLA", List.of("campo.reportar"),
            "CIUDADANO", List.of("api.consumo"),
            "EMPRESA", List.of("api.consumo", "api.indicadores"),
            "REGULADOR", List.of("api.consumo", "api.consumo.todos", "api.indicadores"));

    private final BaseDatos base;
    private IValidacionSesionLocal sesiones;   // IValidacionSesion, la provee C11

    public C10GestorUsuariosRoles(BaseDatos base) { this.base = base; }

    void conectar(IValidacionSesionLocal validacion) { this.sesiones = validacion; }

    static String hash(String clave, String sal) {
        try {
            var spec = new PBEKeySpec(clave.toCharArray(), Base64.getDecoder().decode(sal), 120_000, 256);
            return Base64.getEncoder().encodeToString(
                    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    /** Alta sin sesion: solo la usa la inicializacion del sistema. */
    void sembrar(String usuario, String nombre, String rol, String alcance, String clave) throws SQLException {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        String sal = Base64.getEncoder().encodeToString(bytes);
        try (var db = base.abrir()) {
            Sql.ejecutar(db, "INSERT INTO rel.usuarios(usuario,nombre,rol,alcance,sal,hash) VALUES (?,?,?,?,?,?) "
                    + "ON CONFLICT (usuario) DO UPDATE SET nombre=EXCLUDED.nombre, rol=EXCLUDED.rol, alcance=EXCLUDED.alcance, "
                    + "sal=EXCLUDED.sal, hash=EXCLUDED.hash, activo=true", usuario, nombre, rol, alcance, sal, hash(clave, sal));
        }
    }

    void sembrarRoles() throws SQLException {
        try (var db = base.abrir()) {
            for (var rol : ROLES_INICIALES.entrySet())
                for (String permiso : rol.getValue())
                    Sql.ejecutar(db, "INSERT INTO rel.permisos VALUES (?,?) ON CONFLICT DO NOTHING", rol.getKey(), permiso);
        }
    }

    private void exigirGestion(String token) throws SQLException {
        var sesion = sesiones.validarSesion(token);
        if (!tienePermiso(sesion.rol(), "usuarios.gestionar"))
            throw new ServidorHttp.Prohibido("Se requiere permiso para gestionar usuarios");
    }

    @Override
    public List<Map<String, Object>> usuarios(String token) throws SQLException {
        exigirGestion(token);
        try (var db = base.abrir()) {
            return Sql.mapas(db, "SELECT usuario,nombre,rol,alcance,activo FROM rel.usuarios ORDER BY usuario");
        }
    }

    @Override
    public void guardarUsuario(String token, String usuario, String nombre, String rol, String alcance, String clave)
            throws SQLException {
        exigirGestion(token);
        DecodificadorR12.identificador(usuario, "usuario");
        if (nombre == null || nombre.isBlank()) throw new IllegalArgumentException("Falta el nombre");
        if (permisosDe(rol).isEmpty()) throw new IllegalArgumentException("Rol desconocido: " + rol);
        if (clave == null || clave.length() < 8) throw new IllegalArgumentException("La clave necesita minimo 8 caracteres");
        sembrar(usuario, nombre, rol, alcance == null ? "" : alcance, clave);
    }

    @Override
    public void desactivarUsuario(String token, String usuario) throws SQLException {
        exigirGestion(token);
        if (sesiones.validarSesion(token).usuario().equals(usuario))
            throw new IllegalStateException("No te puedes desactivar a ti mismo");
        try (var db = base.abrir()) {
            if (Sql.ejecutar(db, "UPDATE rel.usuarios SET activo=false WHERE usuario=?", usuario) == 0)
                throw new NoSuchElementException("Usuario desconocido");
        }
    }

    @Override
    public Map<String, List<String>> roles(String token) throws SQLException {
        exigirGestion(token);
        var salida = new TreeMap<String, List<String>>();
        try (var db = base.abrir()) {
            Sql.consultar(db, "SELECT rol,permiso FROM rel.permisos ORDER BY rol,permiso",
                    r -> salida.computeIfAbsent(r.getString(1), k -> new ArrayList<>()).add(r.getString(2)));
        }
        return salida;
    }

    @Override
    public void definirPermisos(String token, String rol, List<String> permisos) throws SQLException {
        exigirGestion(token);
        DecodificadorR12.identificador(rol, "rol");
        if (rol.equals("ADMINISTRADOR") && !permisos.contains("usuarios.gestionar"))
            throw new IllegalStateException("El administrador no puede perder la gestion de usuarios");
        try (var db = base.abrir()) {
            db.setAutoCommit(false);
            Sql.ejecutar(db, "DELETE FROM rel.permisos WHERE rol=?", rol);
            for (String p : permisos)
                Sql.ejecutar(db, "INSERT INTO rel.permisos VALUES (?,?) ON CONFLICT DO NOTHING", rol,
                        DecodificadorR12.identificador(p, "permiso"));
            db.commit();
        }
    }

    @Override
    public boolean tienePermiso(String rol, String permiso) throws SQLException {
        return permisosDe(rol).contains(permiso);
    }

    @Override
    public List<String> permisosDe(String rol) throws SQLException {
        try (var db = base.abrir()) {
            return Sql.consultar(db, "SELECT permiso FROM rel.permisos WHERE rol=? ORDER BY permiso",
                    r -> r.getString(1), rol);
        }
    }

    @Override
    public Optional<Credencial> credencialDe(String usuario) throws SQLException {
        try (var db = base.abrir()) {
            return Sql.consultar(db, "SELECT usuario,nombre,rol,alcance,sal,hash,activo FROM rel.usuarios WHERE usuario=?",
                    r -> new Credencial(r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5),
                            r.getString(6), r.getBoolean(7)), usuario).stream().findFirst();
        }
    }
}
