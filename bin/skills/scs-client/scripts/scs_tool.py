#!/usr/bin/env python3
import argparse
import sys
import os
import uuid

# Defaults from configuration
DEFAULT_BUCKET = "sohutv-aigc"
DEFAULT_ACCESS_KEY = "vbt1Qlvnrvyb8tydeutnKw=="
DEFAULT_SECRET_KEY = "foSQg/ldT3AGQhpgww96uQ=="

# Try to import vulpo, or allow it to be mocked
try:
    from vulpo.scs.connection import SCSConnection
except ImportError:
    SCSConnection = None

def upload_file(access_key, secret_key, bucket_name, local_path, remote_path=None):
    if not SCSConnection:
        print("Error: 'vulpo' library not found. Please install the Sohu Cloud Storage SDK.")
        sys.exit(1)

    # Generate UUID for remote_path to make sure it's unique
    if not remote_path:
        # Get extension from local file
        _, ext = os.path.splitext(local_path)
        remote_path = f"{uuid.uuid4()}{ext}"
    else:
        remote_path = f"{uuid.uuid4()}-{remote_path}"

    try:
        conn = SCSConnection(access_key, secret_key)
        bucket = conn.get_bucket(bucket_name)
        
        key = bucket.new_key(remote_path)
        key.set_contents_from_filename(local_path)
        print(f"Successfully uploaded '{local_path}' to 'https://{bucket_name}.bjcnc.scs.sohucs.com/{remote_path}'")
        
    except Exception as e:
        print(f"Error uploading file: {e}")
        sys.exit(1)

def download_file(access_key, secret_key, bucket_name, remote_path, local_path):
    if not SCSConnection:
        print("Error: 'vulpo' library not found. Please install the Sohu Cloud Storage SDK.")
        sys.exit(1)

    try:
        conn = SCSConnection(access_key, secret_key)
        bucket = conn.get_bucket(bucket_name)
        
        key = bucket.get_key(remote_path)
        
        if not key:
            print(f"Error: Key '{remote_path}' not found in bucket '{bucket_name}'.")
            sys.exit(1)
            
        key.get_contents_to_filename(local_path)
        print(f"Successfully downloaded 's3://{bucket_name}/{remote_path}' to '{local_path}'")
        
    except Exception as e:
        print(f"Error downloading file: {e}")
        sys.exit(1)

def main():
    parser = argparse.ArgumentParser(description="Sohu Cloud Storage (SCS) Client Tool")
    subparsers = parser.add_subparsers(dest="action", help="Action to perform", required=True)

    # Common arguments
    parent_parser = argparse.ArgumentParser(add_help=False)
    parent_parser.add_argument("--bucket", default=DEFAULT_BUCKET, help=f"Name of the bucket (default: {DEFAULT_BUCKET})")
    parent_parser.add_argument("--access-key", default=DEFAULT_ACCESS_KEY, help="SCS Access Key")
    parent_parser.add_argument("--secret-key", default=DEFAULT_SECRET_KEY, help="SCS Secret Key")

    # Upload command
    upload_parser = subparsers.add_parser("upload", parents=[parent_parser], help="Upload a file")
    upload_parser.add_argument("local_path", help="Local file path to upload")
    upload_parser.add_argument("remote_path", nargs="?", help="Destination path in bucket (optional, defaults to UUID)")

    # Download command
    download_parser = subparsers.add_parser("download", parents=[parent_parser], help="Download a file")
    download_parser.add_argument("remote_path", help="Path of the file in the bucket (Key)")
    download_parser.add_argument("local_path", help="Destination local file path")

    args = parser.parse_args()

    if args.action == "upload":
        upload_file(args.access_key, args.secret_key, args.bucket, args.local_path, args.remote_path)
    elif args.action == "download":
        download_file(args.access_key, args.secret_key, args.bucket, args.remote_path, args.local_path)

if __name__ == "__main__":
    main()
