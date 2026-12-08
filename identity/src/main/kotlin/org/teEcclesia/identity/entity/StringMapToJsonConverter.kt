package org.teEcclesia.identity.entity

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter

@Converter
class StringMapToJsonConverter : AttributeConverter<Map<String, String>, String> {
    private val objectMapper = ObjectMapper()
    private val typeRef = object : TypeReference<Map<String, String>>() {}

    override fun convertToDatabaseColumn(attribute: Map<String, String>?): String {
        if (attribute.isNullOrEmpty()) return "{}"
        return objectMapper.writeValueAsString(attribute)
    }

    override fun convertToEntityAttribute(dbData: String?): Map<String, String> {
        if (dbData.isNullOrBlank()) return emptyMap()
        return objectMapper.readValue(dbData, typeRef)
    }
}
