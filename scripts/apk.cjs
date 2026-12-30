// Use the same Android assembler as Expo CLI without launching an emulator.
const path = require('node:path')
const fs = require('node:fs')
const root = path.join(__dirname, '..')
const android = path.join(root, 'android')
const cli = path.dirname(require.resolve('@expo/cli/package.json'))
const {assembleAsync} = require(path.join(cli,'build/src/start/platforms/android/gradle.js'))
fs.chmodSync(path.join(android,'gradlew'),0o755)
assembleAsync(android,{appName:'app',variant:'debug',buildCache:true}).catch(e=>{
  console.error(e.message)
  process.exitCode=1
})
