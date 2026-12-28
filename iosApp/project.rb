#!/usr/bin/env ruby
# Generates iosApp/CourseTimetable.xcodeproj from the sources in this directory.
# Usage: GEM_HOME=/path/to/gems ruby iosApp/project.rb
require 'xcodeproj'
require 'fileutils'

root = File.expand_path(__dir__)
project_path = File.join(root, 'CourseTimetable.xcodeproj')
FileUtils.rm_rf(project_path)
project = Xcodeproj::Project.new(project_path)
project.root_object.attributes['LastSwiftUpdateCheck'] = '2710'
project.root_object.attributes['LastUpgradeCheck'] = '2710'
project.build_configurations.each do |config|
  config.build_settings['IPHONEOS_DEPLOYMENT_TARGET'] = '18.0'
end

app = project.new_target(:application, 'CourseApp', :ios, '18.0')
widget = project.new_target(:app_extension, 'CourseWidget', :ios, '18.0')

app_group = project.main_group.new_group('CourseApp', 'CourseApp')
Dir.glob(File.join(root, 'CourseApp', '*.swift')).sort.each do |path|
  ref = app_group.new_file(File.basename(path))
  app.add_file_references([ref])
end
assets_ref = app_group.new_file('Assets.xcassets')
app.add_resources([assets_ref])

widget_group = project.main_group.new_group('CourseWidget', 'CourseWidget')
widget_ref = widget_group.new_file('CourseWidget.swift')
widget.add_file_references([widget_ref])

config_group = project.main_group.new_group('Config', 'Config')
%w[
  CourseApp-Info.plist CourseApp.entitlements
  CourseWidget-Info.plist CourseWidget.entitlements
].each { |name| config_group.new_file(name) }

shared = {
  'IPHONEOS_DEPLOYMENT_TARGET' => '18.0',
  'SWIFT_VERSION' => '5.0',
  'SWIFT_STRICT_CONCURRENCY' => 'minimal',
    'MARKETING_VERSION' => '1.0.3',
    'CURRENT_PROJECT_VERSION' => '4',
  'GENERATE_INFOPLIST_FILE' => 'NO',
  'FRAMEWORK_SEARCH_PATHS' => [
    '$(inherited)',
    '$(SRCROOT)/../shared/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)',
  ],
  'OTHER_LDFLAGS' => ['$(inherited)', '-framework', 'Shared'],
  # Sandboxed build environments cannot launch swift-plugin-server through sandbox-exec.
  'OTHER_SWIFT_FLAGS' => ['$(inherited)', '-disable-sandbox'],
  'ENABLE_USER_SCRIPT_SANDBOXING' => 'NO',
  'CODE_SIGN_STYLE' => 'Automatic',
}

def apply(target, settings)
  target.build_configurations.each do |config|
    settings.each { |key, value| config.build_settings[key] = value }
  end
end

apply(app, shared.merge(
  'PRODUCT_BUNDLE_IDENTIFIER' => 'com.enderman112.course',
  'PRODUCT_NAME' => 'CourseApp',
  'INFOPLIST_FILE' => 'Config/CourseApp-Info.plist',
  'CODE_SIGN_ENTITLEMENTS' => 'Config/CourseApp.entitlements',
  'TARGETED_DEVICE_FAMILY' => '1,2',
  'ASSETCATALOG_COMPILER_APPICON_NAME' => 'AppIcon',
  'ASSETCATALOG_COMPILER_GLOBAL_ACCENT_COLOR_NAME' => 'AccentColor',
))

apply(widget, shared.merge(
  'PRODUCT_BUNDLE_IDENTIFIER' => 'com.enderman112.course.CourseWidget',
  'PRODUCT_NAME' => 'CourseWidget',
  'INFOPLIST_FILE' => 'Config/CourseWidget-Info.plist',
  'CODE_SIGN_ENTITLEMENTS' => 'Config/CourseWidget.entitlements',
  'TARGETED_DEVICE_FAMILY' => '1,2',
  'APPLICATION_EXTENSION_API_ONLY' => 'YES',
  'SKIP_INSTALL' => 'YES',
  'LD_RUNPATH_SEARCH_PATHS' => ['$(inherited)', '@executable_path/Frameworks', '@executable_path/../../Frameworks'],
))

def add_shared_script(target)
  phase = target.new_shell_script_build_phase('Build Shared framework')
  phase.shell_path = '/bin/sh'
  phase.shell_script = <<~SH
    if [ "${SKIP_SHARED_BUILD:-0}" = "1" ]; then
      echo "Skipping Shared framework build (SKIP_SHARED_BUILD=1)"
      exit 0
    fi
    PREBUILT="${SRCROOT}/../shared/build/xcode-frameworks/${CONFIGURATION}/${SDK_NAME}/Shared.framework/Shared"
    if [ -f "$PREBUILT" ] && [ -z "$(find "${SRCROOT}/../shared/src" "${SRCROOT}/../shared/build.gradle.kts" -type f -newer "$PREBUILT" -print -quit 2>/dev/null)" ]; then
      echo "Using up-to-date prebuilt Shared.framework: $PREBUILT"
      exit 0
    fi
    cd "${SRCROOT}/.."
    ./gradlew :shared:embedAndSignAppleFrameworkForXcode
  SH
  target.build_phases.delete(phase)
  target.build_phases.unshift(phase)
end

add_shared_script(app)
add_shared_script(widget)

app.add_dependency(widget)
embed = app.new_copy_files_build_phase('Embed Foundation Extensions')
embed.dst_subfolder_spec = Xcodeproj::Constants::COPY_FILES_BUILD_PHASE_DESTINATIONS[:plug_ins]
build_file = embed.add_file_reference(widget.product_reference)
build_file.settings = { 'ATTRIBUTES' => ['RemoveHeadersOnCopy'] }

project.save

scheme = Xcodeproj::XCScheme.new
scheme.add_build_target(app)
scheme.set_launch_target(app)
scheme.save_as(project_path, 'CourseApp', true)

puts "Generated #{project_path}"
