// Use the same Android assembler as Expo CLI without launching an emulator.
const path = require('node:path')
const fs = require('node:fs')
const root = path.join(__dirname, '..')
const android = path.join(root, 'android')
const cli = path.dirname(require.resolve('@expo/cli/package.json'))
const {assembleAsync} = require(path.join(cli,'build/src/start/platforms/android/gradle.js'))
fs.chmodSync(path.join(android,'gradlew'),0o755)
const variant = process.argv.includes('--release') ? 'release' : 'debug'
if (variant === 'release' && !(process.env.TABLS_STORE && process.env.TABLS_STORE_PASS)) {
  throw new Error('Set TABLS_STORE and TABLS_STORE_PASS before building a signed APK')
}
assembleAsync(android,{appName:'app',variant,buildCache:true}).catch(e=>{
  console.error(e.message)
  process.exitCode=1
})
