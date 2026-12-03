import java.io.File
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter

// Launch, list, stop and crash service instances for the lab.
// Each instance runs from its boot jar in the background and logs to .lab/logs/.
// The list of instances lives in .lab/instances.tsv.

data class Instance(val name: String, val service: String, val port: Int, val pid: Long, val log: String)

val labDir = layout.projectDirectory.dir(".lab").asFile
val stateFile = File(labDir, "instances.tsv")
val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
val modules = listOf("discovery", "config", "accounts", "web")
val fixedPorts = mapOf("discovery" to 8761, "config" to 8762)
val configNames = mapOf("accounts" to "accounts-service", "web" to "web-service")

fun readInstances(): List<Instance> =
    if (!stateFile.exists()) {
        emptyList()
    } else {
        stateFile.readLines().filter { it.isNotBlank() }.map {
            val f = it.split("\t")
            Instance(f[0], f[1], f[2].toInt(), f[3].toLong(), f[4])
        }
    }

fun writeInstances(instances: List<Instance>) {
    labDir.mkdirs()
    stateFile.writeText(instances.joinToString("") { "${it.name}\t${it.service}\t${it.port}\t${it.pid}\t${it.log}\n" })
}

fun isAlive(i: Instance) = ProcessHandle.of(i.pid).map { it.isAlive }.orElse(false)

fun get(url: String, timeout: Long = 3): HttpResponse<String>? =
    try {
        val request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeout))
            .header("Accept", "application/json").GET().build()
        http.send(request, HttpResponse.BodyHandlers.ofString())
    } catch (e: Exception) {
        null
    }

fun portFree(port: Int) =
    try {
        ServerSocket(port).use { true }
    } catch (e: Exception) {
        false
    }

fun configuredPort(service: String): Int {
    val body = get("http://localhost:8762/${configNames.getValue(service)}/default")?.body()
        ?: throw GradleException("Config Server is not answering on 8762. Start it first: ./gradlew labStart -Pservice=config")
    return Regex("\"server.port\":(\\d+)").find(body)?.groupValues?.get(1)?.toInt()
        ?: throw GradleException("config/config/${configNames.getValue(service)}.yml sets no server.port")
}

fun eurekaInstanceIds(): Set<String>? {
    val body = get("http://localhost:8761/eureka/apps")?.body() ?: return null
    return Regex("\"instanceId\":\"([^\"]+)\"").findAll(body).map { it.groupValues[1] }.toSet()
}

fun bootJar(service: String): File =
    project(":$service").tasks.named("bootJar").get().outputs.files.singleFile

fun startInstance(service: String, requestedPort: Int?): Instance {
    require(service in modules) { "Unknown service '$service'. Use one of $modules" }
    val port = fixedPorts[service] ?: requestedPort ?: generateSequence(configuredPort(service)) { it + 1 }.first { portFree(it) }
    if (!portFree(port)) throw GradleException("Port $port is already in use")
    val name = "$service-$port"
    val log = File(labDir, "logs/$name.log").also { it.parentFile.mkdirs() }
    val java = ProcessHandle.current().info().command().orElse("java")
    val command = mutableListOf(java, "-Xmx256m", "-XX:TieredStopAtLevel=1", "-jar", bootJar(service).absolutePath)
    if (service !in fixedPorts) command += "--server.port=$port"
    val process = ProcessBuilder(command).directory(project(":$service").projectDir)
        .redirectErrorStream(true).redirectOutput(log).start()
    val instance = Instance(name, service, port, process.pid(), log.relativeTo(projectDir).path)
    writeInstances(readInstances().filter { it.name != name } + instance)
    print("Starting $name (pid ${process.pid()}) ")
    val health = if (service == "discovery") "http://localhost:$port/" else "http://localhost:$port/actuator/health"
    repeat(180) {
        if (!process.isAlive) {
            println("FAILED")
            throw GradleException("$name exited. Last lines of ${instance.log}:\n" + log.readLines().takeLast(25).joinToString("\n"))
        }
        if (get(health, 1)?.statusCode() == 200) {
            println("up on http://localhost:$port")
            return instance
        }
        print(".")
        Thread.sleep(1000)
    }
    throw GradleException("$name did not answer on port $port after 180 s. See ${instance.log}")
}

fun findInstance(): Instance {
    val name = findProperty("instance")?.toString()
        ?: throw GradleException("Name the instance: -Pinstance=accounts-3333 (see ./gradlew labList)")
    return readInstances().find { it.name == name } ?: throw GradleException("No instance '$name'. See ./gradlew labList")
}

val bootJars = modules.map { ":$it:bootJar" }

tasks.register("labStart") {
    group = "lab"
    description = "Start one instance: -Pservice=accounts [-Pport=3334]. Accounts and web take their port from the Config Server, or the next free one."
    dependsOn(bootJars)
    doLast {
        val service = findProperty("service")?.toString() ?: throw GradleException("Name the service: -Pservice=$modules")
        startInstance(service, findProperty("port")?.toString()?.toInt())
    }
}

tasks.register("labUp") {
    group = "lab"
    description = "Start discovery, config, accounts and web, in that order."
    dependsOn(bootJars)
    doLast {
        modules.filter { m -> readInstances().none { it.service == m && isAlive(it) } }.forEach { startInstance(it, null) }
    }
}

tasks.register("labList") {
    group = "lab"
    description = "List the instances this lab started, whether each process is alive, and whether Eureka lists it."
    doLast {
        val ids = eurekaInstanceIds()
        println("%-16s %-7s %-8s %-8s %s".format("INSTANCE", "PORT", "PID", "PROCESS", "IN EUREKA"))
        readInstances().forEach { i ->
            val inEureka = when {
                i.service == "discovery" -> "-"
                ids == null -> "?"
                ids.any { it.endsWith(":${i.port}") } -> "yes"
                else -> "no"
            }
            println("%-16s %-7d %-8d %-8s %s".format(i.name, i.port, i.pid, if (isAlive(i)) "alive" else "dead", inEureka))
        }
        if (ids == null) println("(Eureka is not answering on 8761)")
    }
}

tasks.register("labStop") {
    group = "lab"
    description = "Shut an instance down cleanly, so it deregisters from Eureka: -Pinstance=accounts-3333"
    doLast {
        val i = findInstance()
        val handle = ProcessHandle.of(i.pid).orElse(null)
        if (handle == null || !handle.isAlive) {
            println("${i.name} is not running")
        } else {
            val viaActuator =
                try {
                    val request = HttpRequest.newBuilder(URI.create("http://localhost:${i.port}/actuator/shutdown"))
                        .timeout(Duration.ofSeconds(5)).POST(HttpRequest.BodyPublishers.noBody()).build()
                    http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200
                } catch (e: Exception) {
                    false
                }
            if (!viaActuator) handle.destroy()
            handle.onExit().get()
            println("Stopped ${i.name}")
        }
        writeInstances(readInstances().filter { it.name != i.name })
    }
}

tasks.register("labKill") {
    group = "lab"
    description = "Crash an instance: the process dies at once and cannot deregister. -Pinstance=accounts-3333"
    doLast {
        val i = findInstance()
        ProcessHandle.of(i.pid).ifPresent { it.destroyForcibly() }
        println("Killed ${i.name}. It stays in the list as dead until labDown.")
    }
}

tasks.register("labDown") {
    group = "lab"
    description = "Kill every instance this lab started and clear the list."
    doLast {
        readInstances().forEach { i -> ProcessHandle.of(i.pid).ifPresent { it.destroyForcibly() } }
        writeInstances(emptyList())
        println("All lab instances killed")
    }
}

tasks.register("labProbe") {
    group = "lab"
    description = "Send one request per second through web and print the time, the status and how long it took. Ctrl+C to stop."
    doLast {
        val url = findProperty("url")?.toString() ?: "http://localhost:4444/accounts/123456789"
        val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
        println("Probing $url")
        while (true) {
            val start = System.nanoTime()
            val status = get(url, 15)?.statusCode()?.toString() ?: "---"
            val ms = (System.nanoTime() - start) / 1_000_000
            println("${LocalTime.now().format(clock)} $status ${ms}ms")
            Thread.sleep(maxOf(0, 1000 - ms))
        }
    }
}
