import unittest
import io
import os
import tempfile
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError
from play_track import rollout, main


class RolloutTest(unittest.TestCase):
    def test_first_release(self):
        self.assertEqual('internal', rollout({}, '411')['track'])

    def test_new_rollout(self):
        self.assertEqual('inProgress', rollout({'releases': [{'status': 'completed', 'versionCodes': ['403']}]}, '411')['status'])

    def test_active_guard(self):
        for status in ['inProgress', 'halted']:
            with self.assertRaises(ValueError):
                rollout({'releases': [{'status': status, 'versionCodes': ['403']}]}, '411')

    def test_idempotent(self):
        result = rollout({'releases': [{'status': 'inProgress', 'versionCodes': ['411'], 'userFraction': .5}]}, '411')
        self.assertEqual('true', result['already_published'])

    def test_newer_guard(self):
        with self.assertRaises(ValueError):
            rollout({'releases': [{'status': 'completed', 'versionCodes': ['420']}]}, '411')

    def test_target_precedence(self):
        for other in [{'status': 'inProgress', 'versionCodes': ['420']},
                      {'status': 'completed', 'versionCodes': ['420']}]:
            with self.assertRaises(ValueError):
                rollout({'releases': [{'status': 'completed', 'versionCodes': ['411']}, other]}, '411')

    def test_halted_target(self):
        with self.assertRaises(ValueError):
            rollout({'releases': [{'status': 'halted', 'versionCodes': ['411']}]}, '411')

    def test_api_failure(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / 'output'
            responses = [io.BytesIO(b'{"id":"edit"}'),
                         HTTPError('https://play/tracks/production', 500, 'server error', {}, None),
                         io.BytesIO(b'')]
            with patch('play_track.access_token', return_value='token'), \
                 patch('urllib.request.urlopen', side_effect=responses) as request, \
                 patch.dict(os.environ, {'GITHUB_OUTPUT': str(output)}), \
                 patch('sys.argv', ['play_track', 'before', '--package', 'com.sodogku', '--version-code', '411']):
                with self.assertRaises(HTTPError):
                    main()
                self.assertFalse(output.exists())
                self.assertEqual('DELETE', request.call_args.args[0].method)

    def test_listing_preserves_other_fields(self):
        import json
        with tempfile.TemporaryDirectory() as directory:
            metadata = Path(directory)
            (metadata / 'description.txt').write_text('Place every dog.')
            (metadata / 'short_description.txt').write_text('A dog logic puzzle.')
            original = {'language': 'en-US', 'title': 'Sodogku', 'video': 'https://example.com/video',
                        'fullDescription': 'Old text', 'shortDescription': 'Old short text'}
            expected = dict(original, fullDescription='Place every dog.', shortDescription='A dog logic puzzle.')
            responses = [io.BytesIO(json.dumps(value).encode()) for value in
                         [{'id': 'edit'}, original, expected, {}, {'id': 'verification'}, expected, {}]]
            with patch('play_track.access_token', return_value='token'), \
                 patch('urllib.request.urlopen', side_effect=responses) as request, \
                 patch('sys.argv', ['play_track', 'listing', '--package', 'com.sodogku',
                                    '--version-code', '411', '--metadata', str(metadata)]):
                main()
                payload = json.loads(request.call_args_list[2].args[0].data)
                self.assertEqual(expected, payload)
                self.assertTrue(request.call_args_list[5].args[0].full_url.endswith('/edits/verification/listings/en-US'))

    def test_artifact_repository_context(self):
        workflow = Path(__file__).resolve().parents[2] / '.github/workflows/release.yml'
        attachment = workflow.read_text().split('      - name: Attach artifacts\n', 1)[1]
        self.assertIn('GH_REPO: ${{ github.repository }}', attachment)


class WorkflowTest(unittest.TestCase):
    def setUp(self):
        self.path = Path(__file__).resolve().parents[2] / '.github/workflows/release.yml'
        self.workflow = self.path.read_text()

    def test_recovery_skip_conflict(self):
        import subprocess
        import textwrap
        section = self.workflow.split('      - id: tag\n', 1)[1].split('\n  build-number:', 1)[0]
        script = textwrap.dedent(section.split('        run: |\n', 1)[1])
        script = script.replace('${{ github.event_name }}', 'workflow_dispatch')
        with tempfile.TemporaryDirectory() as directory:
            env = dict(os.environ, TAG_INPUT='v0.4.2', EXISTING_BUILD='123', SKIP_APP_STORE='true',
                       GITHUB_OUTPUT=str(Path(directory) / 'output'))
            result = subprocess.run(['bash', '-c', script], env=env, capture_output=True, text=True)
            self.assertNotEqual(0, result.returncode)
            self.assertIn('App Store submission enabled', result.stdout)
            env['SKIP_APP_STORE'] = 'false'
            self.assertEqual(0, subprocess.run(['bash', '-c', script], env=env, capture_output=True).returncode)

    def test_publish_preflight_order(self):
        build = self.workflow.index('      - name: Build release APK')
        self.assertIn('      - name: Revalidate Play track before publishing', self.workflow)
        guard = self.workflow.index('      - name: Revalidate Play track before publishing')
        submit = self.workflow.index('      - name: Submit to Play Console')
        self.assertLess(build, guard)
        self.assertLess(guard, submit)
        self.assertIn('id: play_track', self.workflow[guard:submit])
        self.assertIn('steps.play_track.outputs.track', self.workflow[submit:])
        self.assertIn('group: release-${{ github.repository }}', self.workflow)


if __name__ == '__main__':
    unittest.main()
