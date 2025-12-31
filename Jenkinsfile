#!groovy
// job_name: agent-skills-mcp
@Library('boot-service-ci-jenkins-shared-lib') _
def rootPom = 'pom.xml'
def goalsAndOptions = 'clean package -Dmaven.test.skip=true -U'
def jarFilePath = 'target/agent-skills-mcp.jar'
def domeOSProjectName = 'basic-ai-platform'
def jvmArgs = ' -server -Xss256k -XX:+UseZGC -XX:+AlwaysPreTouch -XX:+UseLargePages ' +
        '-XX:+UseTransparentHugePages -XX:+PrintFlagsFinal -XX:-PrintCommandLineFlags -XX:+HeapDumpOnOutOfMemoryError ' +
        '-Xlog:gc*=debug,safepoint*=debug:file=\\${LOGS_DIR}/gc.log:time,level,tags:filecount=5,filesize=100M ' +
        '-XX:+DisableExplicitGC -XX:-OmitStackTraceInFastThrow --enable-preview ' +
        '-XX:StartFlightRecording=delay=60s,dumponexit=true,filename=\\${LOGS_DIR}/continus_recording.jfr,' +
        'maxsize=1024M,maxage=1d,name=continus_recording -XX:FlightRecorderOptions=repository=\\${LOGS_DIR} ' +
        '-Djava.awt.headless=true -Djava.net.preferIPv4Stack=true -Djava.util.Arrays.useLegacyMergeSort=true ' +
        '-Dfile.encoding=UTF-8'
def jdkVersion = 'jdk24'
if (env.BRANCH_NAME == 'dev') {
    buildBootServiceForDomeOS {
        delegate.rootPom = rootPom
        delegate.goalsAndOptions = goalsAndOptions
        delegate.jarFilePath = jarFilePath
        delegate.springProfile = 'test'
        delegate.jvmArgs = "$jvmArgs -Xms4g -Xmx4g"
        delegate.domeOSProjectName = domeOSProjectName
        delegate.jdkVersion = jdkVersion
        delegate.successCallback = {
            terminalNotifier('build%20success', 'success')
        }
        delegate.failureCallback = {
            terminalNotifier('build%20failed', 'failed')
        }
    }
}
if (env.BRANCH_NAME == 'main') {
    buildBootServiceForDomeOS {
        delegate.rootPom = rootPom
        delegate.goalsAndOptions = goalsAndOptions
        delegate.jarFilePath = jarFilePath
        delegate.springProfile = 'online'
        delegate.jvmArgs = "$jvmArgs -Xms6g -Xmx6g"
        delegate.domeOSProjectName = domeOSProjectName
        delegate.jdkVersion = jdkVersion
        delegate.successCallback = {
            terminalNotifier('build%20success', 'success')
        }
        delegate.failureCallback = {
            terminalNotifier('build%20failed', 'failed')
        }
    }
}
