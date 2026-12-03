package com.sensorsdata.analytics.sso.model.api;

import java.util.List;
import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class ProjectsInfo {
    private String productName;
    private String productCname;
    private List<Project> projects;
}
