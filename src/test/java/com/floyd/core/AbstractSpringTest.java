package com.floyd.core;

import com.floyd.core.spring.SpringTestConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Paths;

import static org.mockito.Mockito.mockStatic;

/**
 * @author floyd
 */
public abstract class AbstractSpringTest extends BaseTest {

    private static MockedStatic<FloydPlugin> pluginDataPathMock;

    @BeforeAll
    static void mockPluginDataPath() {
        ClassPathResource resource = new ClassPathResource("config.yml");
        String folder;
        try {
            folder = resource.getFile().getParent();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        pluginDataPathMock = mockStatic(FloydPlugin.class);
        pluginDataPathMock.when(FloydPlugin::getPluginDataPath).thenReturn(Paths.get(folder));
    }

    @AfterAll
    static void closePluginDataPathMock() {
        if (pluginDataPathMock != null) {
            pluginDataPathMock.close();
            pluginDataPathMock = null;
        }
    }

    protected AnnotationConfigApplicationContext applicationContext = new AnnotationConfigApplicationContext(SpringTestConfig.class);

}
