import java.nio.file.Path
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RegressionResourcesTest {
    @TempDir Path project

    @Test void aVersionCanOverrideTheSceneCatalogAndAddServerTests() {
        File root = project.toFile()
        File version = new File(root, 'versions/example')
        File shared = new File(root, 'tests/src')
        File overlay = new File(version, 'tests')
        String scene = 'client/resources/portalix-regression-scenes.json'
        String instances = 'main/resources/data/portalix_regression/test_instance'
        def resources = new RegressionResources(root, version)
        def create = { File directory, String path ->
            File file = new File(directory, path)
            file.parentFile.mkdirs()
            file.text = '{}'
            file
        }
        assert resources.resolve(scene) == create(shared, scene)
        create(overlay, scene)
        assert resources.resolve(scene) == new File(overlay, scene)
        create(shared, instances + '/carry.json')
        create(shared, instances + '/chunks.json')
        create(overlay, instances + '/chunks.json')
        create(overlay, instances + '/movement.json')
        assert resources.serverTests() == ['carry', 'chunks', 'movement']
    }
}
