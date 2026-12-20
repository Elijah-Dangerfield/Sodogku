import unittest
import io
import os
import tempfile
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError
from play_track import rollout, release_notes, main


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
            (metadata / 'release_notes.txt').write_text('Fixed campaign progression.')
            original = {'language': 'en-US', 'title': 'Sodogku', 'video': 'https://example.com/video',
                        'fullDescription': 'Old text', 'shortDescription': 'Old short text'}
            expected = dict(original, fullDescription='Place every dog.', shortDescription='A dog logic puzzle.')
            track = {'track': 'production', 'releases': [{'name': '0.4.2', 'status': 'inProgress', 'userFraction': .1, 'versionCodes': ['411']}, {'name': '0.4.0', 'status': 'completed', 'versionCodes': ['403']}]}
            updated = release_notes(track, '411', 'Fixed campaign progression.')
            responses = [io.BytesIO(json.dumps(value).encode()) for value in
                         [{'id': 'edit'}, original, track, expected, updated, {}, {'id': 'verification'}, expected, updated, {}]]
            with patch('play_track.access_token', return_value='token'), \
                 patch('urllib.request.urlopen', side_effect=responses) as request, \
                 patch('sys.argv', ['play_track', 'listing', '--package', 'com.sodogku',
                                    '--version-code', '411', '--metadata', str(metadata)]):
                main()
                payload = json.loads(request.call_args_list[3].args[0].data)
                self.assertEqual(expected, payload)
                sent_track = json.loads(request.call_args_list[4].args[0].data)
                self.assertEqual(updated, sent_track)
                self.assertEqual(.1, sent_track['releases'][0]['userFraction'])
                self.assertEqual(track['releases'][1], sent_track['releases'][1])
                self.assertTrue(request.call_args_list[8].args[0].full_url.endswith('/edits/verification/tracks/production'))
                self.assertTrue(request.call_args_list[7].args[0].full_url.endswith('/edits/verification/listings/en-US'))

    def test_notes_preserve_rollout(self):
        track = {'track': 'production', 'releases': [
            {'name': '0.4.2', 'status': 'inProgress', 'userFraction': .1, 'versionCodes': ['411'],
             'releaseNotes': [{'language': 'fr-FR', 'text': 'Existant'}]},
            {'name': 'previous', 'status': 'completed', 'versionCodes': ['403']}]}
        updated = release_notes(track, '411', 'Fixed progression.')
        self.assertEqual(.1, updated['releases'][0]['userFraction'])
        self.assertEqual('inProgress', updated['releases'][0]['status'])
        self.assertEqual('0.4.2', updated['releases'][0]['name'])
        self.assertEqual(['411'], updated['releases'][0]['versionCodes'])
        self.assertEqual(track['releases'][1], updated['releases'][1])
        self.assertEqual([{'language': 'fr-FR', 'text': 'Existant'}, {'language': 'en-US', 'text': 'Fixed progression.'}], updated['releases'][0]['releaseNotes'])
        self.assertEqual(1, len(track['releases'][0]['releaseNotes']))

    def test_notes_require_published_target(self):
        for track in [{}, {'releases': [{'status': 'halted', 'versionCodes': ['411']}]},
                      {'releases': [{'status': 'completed', 'versionCodes': ['412']}]},
                      {'releases': [{'status': 'draft', 'versionCodes': ['411']}]}]:
            with self.assertRaises(ValueError):
                release_notes(track, '411', 'Fixed progression.')

    def test_notes_readback_refuses_rollout_change(self):
        import json
        with tempfile.TemporaryDirectory() as directory:
            metadata = Path(directory)
            for name, value in [('description.txt', 'Place every dog.'), ('short_description.txt', 'A dog puzzle.'), ('release_notes.txt', 'Fixed progression.')]:
                (metadata / name).write_text(value)
            listing = {'title': 'Sodogku', 'fullDescription': 'Place every dog.', 'shortDescription': 'A dog puzzle.'}
            track = {'track': 'production', 'releases': [{'status': 'inProgress', 'versionCodes': ['411'], 'userFraction': .1}]}
            updated = release_notes(track, '411', 'Fixed progression.')
            damaged = dict(updated, releases=[dict(updated['releases'][0], userFraction=1)])
            responses = [io.BytesIO(json.dumps(value).encode()) for value in
                         [{'id': 'edit'}, listing, track, listing, updated, {}, {'id': 'verification'}, listing, damaged, {}]]
            with patch('play_track.access_token', return_value='token'), \
                 patch('urllib.request.urlopen', side_effect=responses), \
                 patch('sys.argv', ['play_track', 'listing', '--package', 'com.sodogku', '--version-code', '411', '--metadata', str(metadata)]):
                with self.assertRaisesRegex(ValueError, 'rollout state differ'):
                    main()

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

    def test_rendered_notes_match_action_contract(self):
        import subprocess
        import textwrap
        section = self.workflow.split('      - name: Render player release notes for Play\n', 1)[1].split('      - name:', 1)[0]
        script = textwrap.dedent(section.split('        run: |\n', 1)[1])
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / 'release-tools/store/en-US/release_notes.txt'
            source.parent.mkdir(parents=True)
            source.write_text('Fixed campaign progression.')
            result = subprocess.run(['bash', '-e', '-c', script], cwd=root, capture_output=True, text=True)
            self.assertEqual(0, result.returncode, result.stderr)
            files = {file.name: file.read_text() for file in (root / 'apps/compose/build/play-release-notes').iterdir() if file.is_file() and file.name.startswith('whatsnew-')}
            self.assertEqual({'whatsnew-en-US': source.read_text()}, files)

    def test_existing_release_is_metadata_only(self):
        names = ['Bundle release AAB', 'Build release APK (for sideload verification)',
                 'Locate AAB', 'Upload AAB artifact', 'Upload APK artifact', 'Submit to Play Console']
        for name in names:
            section = self.workflow.split('      - name: ' + name + '\n', 1)[1].split('      - name:', 1)[0]
            condition = next(line for line in section.splitlines() if line.startswith('        if:'))
            self.assertIn("steps.play_preflight.outputs.already_published != 'true'", condition)
        self.assertIn("--track '${{ steps.play_track.outputs.track }}' --metadata", self.workflow)



if __name__ == '__main__':
    unittest.main()
