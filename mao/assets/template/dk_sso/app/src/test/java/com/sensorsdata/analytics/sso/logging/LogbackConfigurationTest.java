package com.sensorsdata.analytics.sso.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

class LogbackConfigurationTest {

    @Test
    void allConfiguredLogbackComponentsCanBeLoaded() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/logback-spring.xml")) {
            assertThat(input).as("logback-spring.xml").isNotNull();
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            NodeList elements = factory.newDocumentBuilder()
                    .parse(input)
                    .getElementsByTagName("*");

            List<String> componentClasses = new ArrayList<>();
            for (int i = 0; i < elements.getLength(); i++) {
                Element element = (Element) elements.item(i);
                if (element.hasAttribute("class")) {
                    componentClasses.add(element.getAttribute("class"));
                }
            }

            assertThat(componentClasses)
                    .isNotEmpty()
                    .allSatisfy(LogbackConfigurationTest::assertClassLoadable);
        }
    }

    private static void assertClassLoadable(String className) {
        try {
            Class.forName(className, false, LogbackConfigurationTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new AssertionError("Logback component class does not exist: " + className, e);
        }
    }
}
