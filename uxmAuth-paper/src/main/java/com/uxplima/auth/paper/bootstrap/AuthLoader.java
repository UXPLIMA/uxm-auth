package com.uxplima.auth.paper.bootstrap;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;

import com.uxplima.auth.adapter.outbound.Library;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;

public final class AuthLoader implements PluginLoader {

    @Override
    public void classloader(PluginClasspathBuilder classpath) {
        MavenLibraryResolver resolver = new MavenLibraryResolver();
        resolver.addRepository(
                new RemoteRepository.Builder("central", "default", MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR)
                        .build());
        for (Library library : Library.all()) {
            if (!library.name().equals(Library.SQLITE)) {
                resolver.addDependency(new Dependency(new DefaultArtifact(library.coordinates()), null));
            }
        }
        classpath.addLibrary(resolver);
    }
}
