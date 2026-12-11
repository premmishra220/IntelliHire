package com.intellihire.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Converts a dense {@code float[]} embedding vector to/from compact big-endian IEEE-754 binary bytes
 * so MySQL 8.0 stores structured binary vector payloads rather than unstructured text.
 */
@Converter
public class FloatVectorBinaryConverter implements AttributeConverter<float[], byte[]> {

    @Override
    public byte[] convertToDatabaseColumn(float[] vector) {
        if (vector == null) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.allocate(vector.length * Float.BYTES).order(ByteOrder.BIG_ENDIAN);
        for (float value : vector) {
            buffer.putFloat(value);
        }
        return buffer.array();
    }

    @Override
    public float[] convertToEntityAttribute(byte[] dbData) {
        if (dbData == null) {
            return null;
        }
        if (dbData.length % Float.BYTES != 0) {
            throw new IllegalStateException(
                    "Corrupted binary embedding vector byte length: " + dbData.length
            );
        }
        int length = dbData.length / Float.BYTES;
        float[] vector = new float[length];
        ByteBuffer buffer = ByteBuffer.wrap(dbData).order(ByteOrder.BIG_ENDIAN);
        for (int i = 0; i < length; i++) {
            vector[i] = buffer.getFloat();
        }
        return vector;
    }
}
