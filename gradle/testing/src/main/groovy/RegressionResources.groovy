class RegressionResources {
    private final List<File> roots

    RegressionResources(File project, File version) {
        roots = [new File(version, 'tests'), new File(project, 'tests/src')]
    }

    File resolve(String path) {
        roots.collect { new File(it, path) }.find { it.isFile() } ?: new File(roots.last(), path)
    }

    List<String> serverTests() {
        String path = 'main/resources/data/portalix_regression/test_instance'
        roots.collectMany { root ->
            (new File(root, path).listFiles() ?: []).findAll { it.isFile() && it.name.endsWith('.json') }
                .collect { it.name - ~/\.json$/ }
        }.unique().sort()
    }
}
