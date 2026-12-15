// Pipeline de despliegue de TaskTracker (versión independiente). Job: evtc-tasktracker-deploy.
// Construye y prueba, empaqueta y despliega en el servidor por SSH como el usuario de servicio.
pipeline {
  agent any
  options { skipDefaultCheckout(true); disableConcurrentBuilds(); timeout(time: 30, unit: 'MINUTES'); buildDiscarder(logRotator(numToKeepStr: '20')) }
  triggers { pollSCM('H/5 * * * *') }
  stages {
    stage('Obtener revisión') {
      steps { deleteDir(); checkout scm; script { env.REVISION = sh(script: 'git rev-parse HEAD', returnStdout: true).trim(); env.RELEASE_ID = "${env.BUILD_NUMBER}-${env.REVISION.take(12)}" } }
    }
    stage('Backend y pruebas') {
      steps { dir('back') { sh 'mvn -B -ntp clean verify' } }
      post { always { junit testResults: 'back/target/surefire-reports/TEST-*.xml', allowEmptyResults: true } }
    }
    stage('Frontend y regresión') {
      steps { dir('front') { sh 'npm ci --no-audit --no-fund && node --test tests/*.test.cjs && npm run build -- --base-href=/' } }
    }
    stage('Empaquetar') {
      steps {
        sh '''
          set -eu
          mkdir -p dist/$RELEASE_ID/www
          cp back/target/task-tracker-backend-*.jar dist/$RELEASE_ID/app.jar
          cp -r front/dist/frontend/browser/. dist/$RELEASE_ID/www/
          cp deploy/nginx.conf dist/$RELEASE_ID/nginx.conf
          echo "$REVISION" > dist/$RELEASE_ID/revision.txt
          (cd dist/$RELEASE_ID && sha256sum app.jar > SHA256SUMS)
          tar -C dist -czf release.tgz $RELEASE_ID
        '''
        archiveArtifacts artifacts: 'release.tgz', fingerprint: true
      }
    }
    stage('Desplegar') {
      steps {
        sh '''
          set -eu
          S="ssh -o BatchMode=yes -o StrictHostKeyChecking=yes tyrak@host.docker.internal"
          R=/home/tyrak/.cache/evtc-tasktracker-jenkins
          $S "mkdir -p $R && rm -rf $R/$RELEASE_ID"
          cat release.tgz | $S "tar -xz -C $R"
          scp -o BatchMode=yes -o StrictHostKeyChecking=yes deploy/deploy.sh deploy/bootstrap-owner.sh tyrak@host.docker.internal:$R/
          $S "chmod 700 $R/*.sh && $R/deploy.sh $R/$RELEASE_ID"
        '''
      }
    }
  }
}
