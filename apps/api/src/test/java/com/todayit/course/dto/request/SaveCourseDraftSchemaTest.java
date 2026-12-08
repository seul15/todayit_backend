package com.todayit.course.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.converter.ResolvedSchema;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.oas.models.media.Schema;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.providers.ObjectMapperProvider;

class SaveCourseDraftSchemaTest {

  @Test
  @DisplayName("임시저장 요청의 OpenAPI 3.1 스키마에서 조건·장소·예상시간 참조 객체와 필드 설명이 정상 노출된다")
  void resolvesOpenApi31SchemaWithDescriptionsAndValidObjectRefs() {
    // given
    SpringDocConfigProperties properties = new SpringDocConfigProperties();
    ObjectMapperProvider mapperProvider = new ObjectMapperProvider(properties);
    ModelConverters converters = new ModelConverters(true);
    converters.addConverter(new ModelResolver(mapperProvider.jsonMapper()).openapi31(true));

    // when
    ResolvedSchema resolved =
        converters.resolveAsResolvedSchema(new AnnotatedType(SaveCourseDraftRequest.class));
    Map<String, Schema> referencedSchemas = resolved.referencedSchemas;

    // then
    Schema<?> rootSchema = resolved.schema;
    assertThat(rootSchema).isNotNull();
    assertThat(rootSchema.getDescription()).isNotBlank();
    assertThat(rootSchema.getProperties())
        .containsOnlyKeys("courseId", "conditions", "places", "transport", "timeEstimate");

    Schema<?> conditionsProp = (Schema<?>) rootSchema.getProperties().get("conditions");
    assertThat(conditionsProp.get$ref())
        .isEqualTo("#/components/schemas/SaveCourseDraftConditionsRequest");
    assertThat(conditionsProp.getDescription()).isNotBlank();
    assertThat(conditionsProp.getTypes()).isNullOrEmpty();

    Schema<?> timeEstimateProp = (Schema<?>) rootSchema.getProperties().get("timeEstimate");
    assertThat(timeEstimateProp.get$ref())
        .isEqualTo("#/components/schemas/SaveCourseDraftTimeEstimateRequest");
    assertThat(timeEstimateProp.getDescription()).isNotBlank();
    assertThat(timeEstimateProp.getTypes()).isNullOrEmpty();

    Schema<?> conditionsSchema = referencedSchemas.get("SaveCourseDraftConditionsRequest");
    assertThat(conditionsSchema).isNotNull();
    assertThat(conditionsSchema.getDescription()).isNotBlank();
    assertThat(conditionsSchema.getProperties())
        .containsOnlyKeys("region", "startAt", "endAt", "durationMinutes");
    assertThat(((Schema<?>) conditionsSchema.getProperties().get("region")).getDescription())
        .isNotBlank();
    assertThat(((Schema<?>) conditionsSchema.getProperties().get("startAt")).getDescription())
        .isNotBlank();
    assertThat(((Schema<?>) conditionsSchema.getProperties().get("endAt")).getDescription())
        .isNotBlank();
    assertThat(
            ((Schema<?>) conditionsSchema.getProperties().get("durationMinutes")).getDescription())
        .isNotBlank();

    Schema<?> placeSchema = referencedSchemas.get("SaveCourseDraftPlaceRequest");
    assertThat(placeSchema).isNotNull();
    assertThat(placeSchema.getDescription()).isNotBlank();
    assertThat(placeSchema.getProperties())
        .containsOnlyKeys("placeId", "coursePlaceId", "order", "stayMinutes");
    assertThat(((Schema<?>) placeSchema.getProperties().get("placeId")).getDescription())
        .isNotBlank();
    assertThat(((Schema<?>) placeSchema.getProperties().get("coursePlaceId")).getDescription())
        .isNotBlank();
    assertThat(((Schema<?>) placeSchema.getProperties().get("order")).getDescription())
        .isNotBlank();
    assertThat(((Schema<?>) placeSchema.getProperties().get("stayMinutes")).getDescription())
        .isNotBlank();

    Schema<?> timeEstimateSchema = referencedSchemas.get("SaveCourseDraftTimeEstimateRequest");
    assertThat(timeEstimateSchema).isNotNull();
    assertThat(timeEstimateSchema.getDescription()).isNotBlank();
    assertThat(timeEstimateSchema.getProperties())
        .containsOnlyKeys("basedOnVersion", "totalTravelMinutes", "calculatedAt");
  }
}
