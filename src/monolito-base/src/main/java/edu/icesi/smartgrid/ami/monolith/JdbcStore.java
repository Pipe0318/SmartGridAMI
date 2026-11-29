package edu.icesi.smartgrid.ami.monolith;

import java.sql.*;
import java.util.*;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.io.*;
// una sola base local y transacciones sin colas; las llamadas se ejecutan sincronicamente
public final class JdbcStore implements AutoCloseable {
    private final Connection db;
    private static final String[] DDL={
      "CREATE TABLE grid_circuits (id VARCHAR(256) PRIMARY KEY, zone_id VARCHAR(256) NOT NULL)",
      "CREATE TABLE grid_transformers (id VARCHAR(256) PRIMARY KEY, circuit_id VARCHAR(256) NOT NULL, FOREIGN KEY(circuit_id) REFERENCES grid_circuits(id))",
      "CREATE TABLE grid_devices (id VARCHAR(256) PRIMARY KEY, transformer_id VARCHAR(256) NOT NULL, source_kind VARCHAR(32) NOT NULL, FOREIGN KEY(transformer_id) REFERENCES grid_transformers(id))",
      "CREATE TABLE ami_messages (id VARCHAR(256) PRIMARY KEY, fingerprint VARCHAR(64) NOT NULL, run_id VARCHAR(256) NOT NULL, source_kind VARCHAR(32) NOT NULL, sequence_no BIGINT NOT NULL)",
      "CREATE TABLE ami_readings (message_id VARCHAR(256) PRIMARY KEY, meter_id VARCHAR(256) NOT NULL, transformer_id VARCHAR(256) NOT NULL, measured_at VARCHAR(19) NOT NULL, voltage_rms DOUBLE NOT NULL, active_power DOUBLE NOT NULL, cumulative_kwh DOUBLE NOT NULL, event_code VARCHAR(256) NOT NULL, FOREIGN KEY(message_id) REFERENCES ami_messages(id), FOREIGN KEY(meter_id) REFERENCES grid_devices(id), FOREIGN KEY(transformer_id) REFERENCES grid_transformers(id))",
      "CREATE TABLE ami_reports (message_id VARCHAR(256) PRIMARY KEY, terminal_id VARCHAR(256) NOT NULL, asset_kind VARCHAR(32) NOT NULL, asset_id VARCHAR(256) NOT NULL, reported_at VARCHAR(19) NOT NULL, report_kind VARCHAR(256) NOT NULL, FOREIGN KEY(message_id) REFERENCES ami_messages(id))",
      "CREATE TABLE ami_events (message_id VARCHAR(256) PRIMARY KEY, event_code VARCHAR(256) NOT NULL, category VARCHAR(64) NOT NULL, priority_no INTEGER, op_state VARCHAR(32) NOT NULL, occurred_at VARCHAR(19) NOT NULL, asset_id VARCHAR(256) NOT NULL, recognized BOOLEAN NOT NULL, CHECK (CHAR_LENGTH(category)<=64), FOREIGN KEY(message_id) REFERENCES ami_messages(id))",
      "CREATE TABLE grid_state (meter_id VARCHAR(256) PRIMARY KEY, measured_at VARCHAR(19) NOT NULL, op_state VARCHAR(32) NOT NULL, message_id VARCHAR(256) NOT NULL, FOREIGN KEY(meter_id) REFERENCES grid_devices(id), FOREIGN KEY(message_id) REFERENCES ami_messages(id))"
    };
    public JdbcStore(String url, String user, String password) throws SQLException {
        try { Class.forName("org.hsqldb.jdbcDriver"); } catch(ClassNotFoundException e){throw new SQLException("falta driver JDBC de HSQLDB",e);}
        db=DriverManager.getConnection(url,user,password);
        try {
            db.setAutoCommit(false);
            for(String ddl:DDL) {
                String name=ddl.split(" ")[2].toUpperCase(Locale.ROOT);
                try(var rs=db.getMetaData().getTables(null,null,name,new String[]{"TABLE"})) { if(rs.next())continue; }
                try(var st=db.createStatement()){st.executeUpdate(ddl);}
            }
            ensureIndex("AMI_READINGS","IX_AMI_HISTORY","CREATE INDEX ix_ami_history ON ami_readings(meter_id, measured_at)");
            ensureIndex("AMI_EVENTS","IX_AMI_EVENTS_TIME","CREATE INDEX ix_ami_events_time ON ami_events(occurred_at)");
            db.commit();
        } catch(SQLException|RuntimeException e){try{db.close();}catch(SQLException close){e.addSuppressed(close);}throw e;}
    }
    private void ensureIndex(String table,String index,String ddl)throws SQLException {
        try(var rs=db.getMetaData().getIndexInfo(null,null,table,false,false)){while(rs.next())if(index.equalsIgnoreCase(rs.getString("INDEX_NAME")))return;}
        try(var st=db.createStatement()){st.executeUpdate(ddl);}
    }
    @FunctionalInterface private interface Work<T>{T run() throws SQLException;}
    private synchronized <T> T transaction(Work<T> action)throws SQLException {
        try {T result=action.run();db.commit();return result;}
        catch(SQLException|RuntimeException e){try{db.rollback();}catch(SQLException rollback){e.addSuppressed(rollback);}throw e;}
    }
    private PreparedStatement statement(String sql,Object...values)throws SQLException {
        var p=db.prepareStatement(sql);
        try{for(int i=0;i<values.length;i++)p.setObject(i+1,values[i]);return p;}
        catch(SQLException e){p.close();throw e;}
    }
    private int update(String sql,Object...values)throws SQLException{try(var p=statement(sql,values)){return p.executeUpdate();}}
    private List<List<String>> rows(String sql,Object...values)throws SQLException {
        var result=new ArrayList<List<String>>();try(var p=statement(sql,values);var rs=p.executeQuery()){
            int n=rs.getMetaData().getColumnCount();while(rs.next()){var row=new ArrayList<String>();for(int i=1;i<=n;i++)row.add(rs.getString(i));result.add(row);}
        }return result;
    }
    public void register(Topology.Circuit c)throws SQLException{transaction(()->{registerRow("grid_circuits",List.of(c.id(),c.zone()),"INSERT INTO grid_circuits VALUES (?,?)");return null;});}
    public void register(Topology.Transformer t)throws SQLException{transaction(()->{registerRow("grid_transformers",List.of(t.id(),t.circuitId()),"INSERT INTO grid_transformers VALUES (?,?)");return null;});}
    public void register(Topology.Device d)throws SQLException{transaction(()->{registerRow("grid_devices",List.of(d.id(),d.transformerId(),d.kind().name()),"INSERT INTO grid_devices VALUES (?,?,?)");return null;});}
    // estos registros se cargaran desde la topologia aprobada; no se crean a partir de un datagrama
    private void registerRow(String table,List<String> values,String insert)throws SQLException {
        var old=rows("SELECT * FROM "+table+" WHERE id=?",values.getFirst());
        if(old.isEmpty())update(insert,values.toArray());else if(!old.getFirst().equals(values))throw new IllegalArgumentException("topologia en conflicto");
    }
    private static String fingerprint(Object...values){
        // la longitud de cada campo evita colisiones por separadores dentro de ids
        try{var bytes=new ByteArrayOutputStream();try(var out=new DataOutputStream(bytes)){for(Object v:values){byte[] text=String.valueOf(v).getBytes(StandardCharsets.UTF_8);out.writeInt(text.length);out.write(text);}}
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    private Receipt previous(MessageMetadata meta,String hash)throws SQLException {
        var rows=rows("SELECT fingerprint FROM ami_messages WHERE id=?",meta.messageId());
        if(rows.isEmpty())return null;
        return new Receipt(meta.messageId(),hash.equals(rows.getFirst().getFirst())?Receipt.Status.DUPLICATE:Receipt.Status.CONFLICT);
    }
    private void insertMessage(MessageMetadata m,String hash)throws SQLException{update("INSERT INTO ami_messages VALUES (?,?,?,?,?)",m.messageId(),hash,m.runId(),m.sourceKind().name(),m.sequenceNumber());}
    private void insertEvent(MessageMetadata m,String code,Classification c,String time,String asset)throws SQLException {
        if(c.event())update("INSERT INTO ami_events VALUES (?,?,?,?,?,?,?,?)",m.messageId(),code,c.category(),c.priority(),c.state().name(),time,asset,c.recognized());
    }
    public Receipt store(TelemetryEnvelope envelope,Classification classification)throws SQLException {
        var r=envelope.payload();var m=envelope.metadata();String timestamp=Validation.TIME.format(r.timestamp());
        String hash=fingerprint("telemetry",m.runId(),m.sourceKind(),m.sequenceNumber(),r.meterId(),r.transformerId(),timestamp,r.voltageRms(),r.activePower(),r.cumulativeKwh(),r.eventCode());
        return transaction(()->{
            var prior=previous(m,hash);if(prior!=null)return prior;
            var devices=rows("SELECT transformer_id,source_kind FROM grid_devices WHERE id=?",r.meterId());
            if(devices.isEmpty()||!devices.getFirst().equals(List.of(r.transformerId(),m.sourceKind().name())))return new Receipt(m.messageId(),Receipt.Status.REJECTED);
            insertMessage(m,hash);
            update("INSERT INTO ami_readings VALUES (?,?,?,?,?,?,?,?)",m.messageId(),r.meterId(),r.transformerId(),timestamp,r.voltageRms(),r.activePower(),r.cumulativeKwh(),r.eventCode());
            insertEvent(m,r.eventCode(),classification,timestamp,r.transformerId());
            var old=rows("SELECT measured_at,op_state FROM grid_state WHERE meter_id=?",r.meterId());
            if(old.isEmpty())update("INSERT INTO grid_state VALUES (?,?,?,?)",r.meterId(),timestamp,classification.state().name(),m.messageId());
            else {
                int order=timestamp.compareTo(old.getFirst().getFirst());
                // una lectura atrasada se conserva pero no cambia el estado actual; en empate prima la alerta demo
                if(order>0||(order==0&&classification.state().demoRank()>OperationalState.valueOf(old.getFirst().get(1)).demoRank()))
                    update("UPDATE grid_state SET measured_at=?,op_state=?,message_id=? WHERE meter_id=?",timestamp,classification.state().name(),m.messageId(),r.meterId());
            }
            return new Receipt(m.messageId(),Receipt.Status.PERSISTED);
        });
    }
    public Receipt store(FieldReportEnvelope envelope,Classification classification)throws SQLException {
        var r=envelope.payload();var m=envelope.metadata();String time=Validation.TIME.format(r.reportedAt());
        String hash=fingerprint("field",m.runId(),m.sourceKind(),m.sequenceNumber(),r.terminalId(),r.affectedAssetKind(),r.affectedAssetId(),time,r.reportKind());
        return transaction(()->{
            var prior=previous(m,hash);if(prior!=null)return prior;
            // la relacion de fusibles y acometidas con la red se definira con el inventario real
            if(r.affectedAssetKind()==AssetKind.TRANSFORMER&&rows("SELECT id FROM grid_transformers WHERE id=?",r.affectedAssetId()).isEmpty())return new Receipt(m.messageId(),Receipt.Status.REJECTED);
            insertMessage(m,hash);update("INSERT INTO ami_reports VALUES (?,?,?,?,?,?)",m.messageId(),r.terminalId(),r.affectedAssetKind().name(),r.affectedAssetId(),time,r.reportKind());
            insertEvent(m,r.reportKind(),classification,time,r.affectedAssetId());
            return new Receipt(m.messageId(),Receipt.Status.PERSISTED);
        });
    }
    public record Reading(String messageId,Telemetry telemetry){}
    public record Event(String messageId,String code,String category,Integer priority,OperationalState state,String occurredAt,String assetId,boolean recognized){}
    public List<Reading> history(String meter,LocalDateTime start,LocalDateTime end)throws SQLException {
        Validation.id(meter,"meter_id");Validation.time(start);Validation.time(end);if(!start.isBefore(end))throw new IllegalArgumentException("intervalo invalido");
        return transaction(()->{var result=new ArrayList<Reading>();try(var p=statement("SELECT message_id,meter_id,transformer_id,measured_at,voltage_rms,active_power,cumulative_kwh,event_code FROM ami_readings WHERE meter_id=? AND measured_at>=? AND measured_at<? ORDER BY measured_at,message_id",meter,Validation.TIME.format(start),Validation.TIME.format(end));var rs=p.executeQuery()){
            while(rs.next())result.add(new Reading(rs.getString(1),new Telemetry(rs.getString(2),rs.getString(3),Validation.time(rs.getString(4)),rs.getDouble(5),rs.getDouble(6),rs.getDouble(7),rs.getString(8))));
        }return List.copyOf(result);});
    }
    public List<Event> events()throws SQLException {
        return transaction(()->{var result=new ArrayList<Event>();try(var p=statement("SELECT * FROM ami_events ORDER BY occurred_at DESC,message_id");var rs=p.executeQuery()){
            while(rs.next()){int priority=rs.getInt(4);Integer value=rs.wasNull()?null:priority;result.add(new Event(rs.getString(1),rs.getString(2),rs.getString(3),value,OperationalState.valueOf(rs.getString(5)),rs.getString(6),rs.getString(7),rs.getBoolean(8)));}
        }return List.copyOf(result);});
    }
    private OperationalState aggregate(List<List<String>> states){
        if(states.isEmpty())return OperationalState.UNKNOWN;
        return states.stream().map(r->r.getFirst()==null?OperationalState.UNKNOWN:OperationalState.valueOf(r.getFirst())).max(Comparator.comparingInt(OperationalState::demoRank)).orElseThrow();
    }
    public OperationalState deviceState(String meter)throws SQLException{return transaction(()->aggregate(rows("SELECT op_state FROM grid_state WHERE meter_id=?",meter)));}
    public OperationalState transformerState(String transformer)throws SQLException{return transaction(()->aggregate(rows("SELECT s.op_state FROM grid_devices d LEFT JOIN grid_state s ON d.id=s.meter_id WHERE d.transformer_id=?",transformer)));}
    public OperationalState circuitState(String circuit)throws SQLException{return transaction(()->{
        var ts=rows("SELECT id FROM grid_transformers WHERE circuit_id=?",circuit);
        return ts.stream().map(t->{try{return aggregate(rows("SELECT s.op_state FROM grid_devices d LEFT JOIN grid_state s ON d.id=s.meter_id WHERE d.transformer_id=?",t.getFirst()));}catch(SQLException e){throw new IllegalStateException(e);}}).max(Comparator.comparingInt(OperationalState::demoRank)).orElse(OperationalState.UNKNOWN);
    });}
    public int readingCount()throws SQLException{return transaction(()->Integer.parseInt(rows("SELECT COUNT(*) FROM ami_readings").getFirst().getFirst()));}
    public int reportCount()throws SQLException{return transaction(()->Integer.parseInt(rows("SELECT COUNT(*) FROM ami_reports").getFirst().getFirst()));}
    @Override public synchronized void close()throws SQLException{try(var s=db.createStatement()){s.execute("SHUTDOWN");}finally{db.close();}}
}
