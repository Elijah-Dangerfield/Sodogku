require 'xcodeproj'
Dir.chdir(__dir__)
p = Xcodeproj::Project.new('Driver.xcodeproj')
t = p.new_target(:ui_test_bundle, 'Driver', :ios, '18.0')
t.add_file_references([p.new_file('Driver/DriverTests.swift')])
t.build_configurations.each { |c| c.build_settings.merge!('PRODUCT_BUNDLE_IDENTIFIER'=>'llc.nightjarlabs.reeldriver','GENERATE_INFOPLIST_FILE'=>'YES','SWIFT_VERSION'=>'5.0','TARGETED_DEVICE_FAMILY'=>'1,2','CODE_SIGNING_ALLOWED'=>'NO','CODE_SIGN_IDENTITY'=>'-') }
s = Xcodeproj::XCScheme.new; s.add_test_target(t); s.save_as(p.path,'Driver'); p.save
