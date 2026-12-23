package fr.ses10doigts.tradeIO5.model.entity.dca.bench;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendMixCalculator.SmaSet;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** {@link SmaSet} en colonne JSON. */
@Converter
public class SmaSetConverter implements AttributeConverter<SmaSet, String> {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(SmaSet set) {
        try {
            return set == null ? null : JSON.writeValueAsString(set);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public SmaSet convertToEntityAttribute(String json) {
        try {
            return json == null ? null : JSON.readValue(json, SmaSet.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Jeu SMA Bull illisible : " + e.getMessage(), e);
        }
    }
}
