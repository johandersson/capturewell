description = "TR-Datastore-XStream"

plugins {
    id("java-library")
    id("au.com.trgtd.migration.antpathsourceset")
}

dependencies {
    api(project(":au.com.trgtd.tr.appl"))
    api(project(":au.com.trgtd.tr.datastore"))
    api(project(":tr.model"))

    implementation(project(":au.com.trgtd.tr.calendar"))
    implementation(project(":au.com.trgtd.tr.prefs.data"))
    implementation(project(":au.com.trgtd.tr.runtime"))

    implementation(libs.xstream)
    implementation(libs.netbeans.api.openide.awt)
    testRuntimeOnly(files("../xstream-1.4.19/release/modules/ext/xpp3_min-1.1.3.4.O.jar"))
}
