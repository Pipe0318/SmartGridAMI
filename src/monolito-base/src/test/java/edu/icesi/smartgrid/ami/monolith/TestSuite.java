package edu.icesi.smartgrid.ami.monolith;

public final class TestSuite {
    private static int passed;
    static void check(String name, Runnable action) {
        try { action.run(); passed++; System.out.println("OK " + name); }
        catch (Throwable e) { throw new AssertionError("FALLO " + name, e); }
    }
    static void eq(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("esperado=" + expected + ", actual=" + actual);
    }
    static void reject(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException e) { return; }
        throw new AssertionError("se esperaba rechazo");
    }
    public static void main(String[] args) {
        BootstrapTests.run();
       DomainTests.run();
       EventTests.run();
       PersistenceTests.run();
       System.out.println("PRUEBAS OK: " + passed);
    }
}
