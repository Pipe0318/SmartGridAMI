package edu.icesi.smartgrid.ami.monolith;

import java.sql.SQLException;
import java.util.Map;
// c1 coordina c2, c3 y c4 en la misma llamada; aun no expone un endpoint ice
public final class IngestionService {
    private final JdbcStore store;private final EventClassifier classifier;private final AmiDecoder decoder=new AmiDecoder();
    public IngestionService(JdbcStore store,EventClassifier classifier){this.store=java.util.Objects.requireNonNull(store);this.classifier=java.util.Objects.requireNonNull(classifier);}
    public Receipt receiveTelemetry(Map<String,String> fields,MessageMetadata meta)throws SQLException{return receiveTelemetry(new TelemetryEnvelope(decoder.decode(fields),meta));}
    public Receipt receiveTelemetry(TelemetryEnvelope input)throws SQLException{return store.store(input,classifier.classify(input.payload()));}
    public Receipt receiveFieldReport(FieldReportEnvelope input)throws SQLException{return store.store(input,classifier.classify(input.payload()));}
}
