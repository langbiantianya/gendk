package com.sensorsdata.analytics.sso.model.api;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class Project {
    private int id;
    private String name;
    private String cname;
    private String status;
}
