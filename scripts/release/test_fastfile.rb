require 'minitest/autorun'
require 'ostruct'

$lanes = {}
def default_platform(*); end
def platform(*); yield; end
def before_all; end
def desc(*); end
def lane(name, &block); $lanes[name] = block; end
def app_store_connect_api_key(**); {}; end
module UI
  def self.user_error!(message); raise ArgumentError, message; end
end
module Spaceship
  module ConnectAPI
    class App
      class << self
        attr_accessor :current
        def find(*); current || OpenStruct.new(id: 'app'); end
      end
    end
    class Build
      class << self
        attr_accessor :builds, :query
        def all(**query)
          self.query = query
          builds
        end
      end
    end
  end
end
load File.expand_path('../../apps/ios/fastlane/Fastfile', __dir__)

class UploadTest < Minitest::Test
  def setup
    @directory = Dir.mktmpdir
    @app = OpenStruct.new(id: 'app', versions: [])
    @app.define_singleton_method(:get_app_store_versions) { |**| versions }
    Spaceship::ConnectAPI::App.current = @app
    %w[ASC_KEY_ID ASC_ISSUER_ID ASC_KEY_P8_BASE64].each { |key| ENV[key] = 'test' }
    ENV['GITHUB_OUTPUT'] = File.join(@directory, 'output')
    Spaceship::ConnectAPI::Build.builds = [OpenStruct.new(version: '123', processing_state: 'VALID', expired: false)]
  end

  def teardown
    ENV.delete('GITHUB_OUTPUT')
    %w[ASC_KEY_ID ASC_ISSUER_ID ASC_KEY_P8_BASE64].each { |key| ENV.delete(key) }
    FileUtils.rm_rf(@directory)
  end

  def test_valid_upload
    record_uploaded_build!('0.4.2', '123')
    assert_equal "uploaded=true\n", File.read(ENV['GITHUB_OUTPUT'])
    assert_equal({app_id: 'app', version: '0.4.2', build_number: '123'}, Spaceship::ConnectAPI::Build.query)
  end

  def test_bad_uploads
    [{version: '124'}, {processing_state: 'INVALID'}, {expired: true}].each do |change|
      build = {version: '123', processing_state: 'VALID', expired: false}.merge(change)
      Spaceship::ConnectAPI::Build.builds = [OpenStruct.new(build)]
      assert_raises(ArgumentError) { record_uploaded_build!('0.4.2', '123') }
      refute File.exist?(ENV['GITHUB_OUTPUT'])
    end
  end

  def test_processing_beta
    Spaceship::ConnectAPI::Build.builds.first.processing_state = 'PROCESSING'
    assert_raises(ArgumentError) { record_uploaded_build!('0.4.2', '123') }
    record_uploaded_build!('0.4.2', '123', require_valid: false)
    assert File.exist?(ENV['GITHUB_OUTPUT'])
  end

  def test_review_guard
    [[], [OpenStruct.new(version_string: '0.4.2', app_store_state: 'WAITING_FOR_REVIEW')],
     [OpenStruct.new(version_string: '0.4.2', app_store_state: 'IN_REVIEW')]].each do |records|
      @app.versions = records
      define_singleton_method(:submit_uploaded_build) { |*| flunk 'Must not submit' }
      assert_raises(ArgumentError) { instance_exec({version: '0.4.2', build: '123'}, &$lanes[:submit_existing]) }
    end
  end

  def test_resume_exact_build
    @app.versions = [OpenStruct.new(version_string: '0.4.2', app_store_state: 'PREPARE_FOR_SUBMISSION')]
    define_singleton_method(:build_and_upload) { |**| flunk 'Must not rebuild' }
    define_singleton_method(:upload_to_testflight) { |**| flunk 'Must not upload' }
    define_singleton_method(:submit_uploaded_build) { |*args| @submission = args }
    instance_exec({version: '0.4.2', build: '123'}, &$lanes[:submit_existing])
    assert_equal [{}, '0.4.2', '123'], @submission
    assert_equal '123', Spaceship::ConnectAPI::Build.query[:build_number]
  end

  def test_store_metadata
    source = File.join(@directory, 'source')
    FileUtils.mkdir_p(source)
    File.write(File.join(source, 'description.txt'), 'Place the dogs.')
    File.write(File.join(source, 'release_notes.txt'), 'Fixed campaign progression.')
    ENV['TESTFLIGHT_CHANGELOG'] = 'technical commit details'
    metadata = build_release_notes_metadata(source)
    assert_equal 'Place the dogs.', File.read(File.join(metadata, 'en-US/description.txt'))
    assert_equal 'Fixed campaign progression.', File.read(File.join(metadata, 'en-US/release_notes.txt'))
  ensure
    ENV.delete('TESTFLIGHT_CHANGELOG')
    FileUtils.rm_rf(metadata) if metadata
  end
end
