package com.sensorsdata.analytics.sso.exceptions;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

@Getter
@ToString
@EqualsAndHashCode(callSuper = false)
public class NoProjectAccessPermissionException extends Exception {
    private static final long serialVersionUID = 6666093540575772483L;

    private final String project;

    public NoProjectAccessPermissionException(String project) {
        super("no project access permission, project is " + project);
        this.project = project;
    }

    public NoProjectAccessPermissionException() {
        super("no project access permission");
        this.project = null;
    }
}
