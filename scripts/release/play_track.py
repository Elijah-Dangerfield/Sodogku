"""Validate a Play rollout and manage its release metadata."""
import argparse
import copy
import base64
import json
import os
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path


def rollout(track, version):
    releases = track.get('releases', [])
    for release in releases:
        codes = release.get('versionCodes', [])
        status = release.get('status')
        if status == 'halted':
            raise ValueError('A production rollout is halted; resolve it before publishing')
        if status == 'inProgress' and str(version) not in codes:
            raise ValueError('Another production rollout exists; resolve it before replacing it')
        if any(int(code) > int(version) for code in codes):
            raise ValueError('Production already contains a newer version code')
    for release in releases:
        if str(version) in release.get('versionCodes', []) and release.get('status') in ('completed', 'inProgress'):
            return {'track': 'production', 'status': release['status'], 'already_published': 'true'}
    return {'track': 'production' if releases else 'internal',
            'status': 'inProgress' if releases else 'completed', 'already_published': 'false'}


def release_notes(track, version, text):
    if not text or len(text) > 500:
        raise ValueError('Release notes must contain 1 to 500 characters')
    rollout(track, version)
    updated = copy.deepcopy(track)
    targets = [release for release in updated.get('releases', []) if str(version) in release.get('versionCodes', [])]
    if len(targets) != 1 or targets[0].get('status') not in ('completed', 'inProgress'):
        raise ValueError('Requested release must already be published on the selected track')
    target = targets[0]
    target['releaseNotes'] = [note for note in target.get('releaseNotes', []) if note.get('language') != 'en-US']
    target['releaseNotes'].append({'language': 'en-US', 'text': text})
    return updated


def access_token():
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import padding
    account = json.loads(os.environ['PLAY_SERVICE_ACCOUNT_JSON'])
    def encode(value):
        return base64.urlsafe_b64encode(value).rstrip(b'=')
    now = int(time.time())
    header = {'alg': 'RS256', 'typ': 'JWT'}
    claims = {'iss': account['client_email'], 'scope': 'https://www.googleapis.com/auth/androidpublisher',
              'aud': 'https://oauth2.googleapis.com/token', 'iat': now, 'exp': now + 3600}
    unsigned = encode(json.dumps(header).encode()) + b'.' + encode(json.dumps(claims).encode())
    key = serialization.load_pem_private_key(account['private_key'].encode(), password=None)
    signature = key.sign(unsigned, padding.PKCS1v15(), hashes.SHA256())
    data = urllib.parse.urlencode({'grant_type': 'urn:ietf:params:oauth:grant-type:jwt-bearer',
                                  'assertion': (unsigned + b'.' + encode(signature)).decode()}).encode()
    with urllib.request.urlopen('https://oauth2.googleapis.com/token', data=data, timeout=30) as response:
        return json.load(response)['access_token']


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('mode', choices=['before', 'after', 'listing'])
    parser.add_argument('--package', required=True)
    parser.add_argument('--version-code', required=True)
    parser.add_argument('--track', choices=['production', 'internal'], default='production')
    parser.add_argument('--metadata', type=Path)
    args = parser.parse_args()
    token = access_token()
    base = 'https://androidpublisher.googleapis.com/androidpublisher/v3/applications/' + urllib.parse.quote(args.package, safe='')
    def call(method, path, payload=None):
        request = urllib.request.Request(base + path, method=method,
            headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'},
            data=json.dumps(payload).encode() if payload is not None else None)
        with urllib.request.urlopen(request, timeout=30) as response:
            body = response.read()
            return json.loads(body) if body else None
    edit = call('POST', '/edits', {})['id']
    committed = False
    try:
        path = '/edits/' + edit
        if args.mode == 'listing':
            listing = call('GET', path + '/listings/en-US')
            track_path = '/tracks/' + args.track
            track = call('GET', path + track_path)
            expected_track = release_notes(track, args.version_code, (args.metadata / 'release_notes.txt').read_text().strip())
            for field, filename in [('fullDescription', 'description.txt'), ('shortDescription', 'short_description.txt')]:
                value = (args.metadata / filename).read_text().strip()
                if not value: raise ValueError('Empty listing field: ' + field)
                listing[field] = value
            result = call('PUT', path + '/listings/en-US', listing)
            print(json.dumps(result))
            call('PUT', path + track_path, expected_track)
            call('POST', path + ':commit', {})
            committed = True
            verification_edit = call('POST', '/edits', {})['id']
            try:
                saved = call('GET', '/edits/' + verification_edit + '/listings/en-US')
                for field in ['title', 'video', 'fullDescription', 'shortDescription']:
                    if saved.get(field) != listing.get(field):
                        raise ValueError('Listing readback differs for ' + field)
                print(json.dumps(saved))
                saved_track = call('GET', '/edits/' + verification_edit + track_path)
                if saved_track != expected_track:
                    raise ValueError('Release notes or rollout state differ after commit')
                print(json.dumps(saved_track))
            finally:
                call('DELETE', '/edits/' + verification_edit)
            return
        try:
            track = call('GET', path + '/tracks/' + args.track)
        except urllib.error.HTTPError as error:
            if error.code != 404: raise
            track = {'track': args.track, 'releases': []}
        print(json.dumps(track))
        if args.mode == 'before':
            print(json.dumps(call('GET', path + '/listings/en-US')))
            result = rollout(track, args.version_code)
            if result['track'] == 'internal':
                try:
                    internal = call('GET', path + '/tracks/internal')
                except urllib.error.HTTPError as error:
                    if error.code != 404: raise
                    internal = {'track': 'internal', 'releases': []}
                print(json.dumps(internal))
                result = rollout(internal, args.version_code)
                result['track'] = 'internal'
                result['status'] = 'completed'
            if os.environ.get('GITHUB_OUTPUT'):
                with Path(os.environ['GITHUB_OUTPUT']).open('a') as stream:
                    for key, value in result.items(): stream.write(f'{key}={value}\n')
        elif not any(str(args.version_code) in release.get('versionCodes', [])
                     and release.get('status') in ('completed', 'inProgress')
                     for release in track.get('releases', [])):
            raise ValueError('Requested version code is absent from the committed Play track')
    finally:
        if not committed: call('DELETE', '/edits/' + edit)


if __name__ == '__main__':
    main()
