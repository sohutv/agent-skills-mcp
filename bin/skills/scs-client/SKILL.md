---
name: scs-client
description: Client for Sohu Cloud Storage (SCS). Use this skill when the user wants to upload to or download files from SCS. configured with default credentials for 'sohutv-aigc' bucket.
---

# SCS Client

## Overview

This skill provides a command-line interface to interact with Sohu Cloud Storage (SCS). It allows users to upload local files to an SCS bucket and download files from an SCS bucket to the local filesystem.

## Prerequisites

The tool requires the `vulpo` Python library. Install it using the following command:

```bash
pip install https://sohutv-aigc.bjcnc.scs.sohucs.com/sdks/scs-python-sdk/dist/vulpo-1.2.2-py3-none-any.whl
```

## Tools

### SCS Tool (`scripts/scs_tool.py`)

The main tool is a Python script that uses the SCS SDK (`vulpo` library) to perform file operations. It is pre-configured with default credentials and bucket information.

#### Defaults

- **Bucket:** `sohutv-aigc`
- **Access Key:** `vbt1Qlvnrvyb8tydeutnKw==`
- **Secret Key:** `foSQg/ldT3AGQhpgww96uQ==`

#### Usage

**Upload:**
```bash
python3 scripts/scs_tool.py upload <local_path> [remote_path] [--bucket BUCKET]
```
If `remote_path` is omitted, a unique path (UUID) will be generated automatically.

**Download:**
```bash
python3 scripts/scs_tool.py download <remote_path> <local_path> [--bucket BUCKET]
```

#### Examples

**Upload a file (auto-generated remote path):**
```bash
python3 scripts/scs_tool.py upload ./image.jpg
# Output: Successfully uploaded './image.jpg' to 's3://sohutv-aigc/550e8400-e29b-41d4-a716-446655440000.jpg'
```

**Upload a file (specific remote path):**
```bash
python3 scripts/scs_tool.py upload ./image.jpg custom/folder/image.jpg
```

**Download a file:**
```bash
python3 scripts/scs_tool.py download 550e8400-e29b-41d4-a716-446655440000.jpg ./downloaded_image.jpg
```

## Requirements

- Python 3.11
- `vulpo` Python library (Sohu Cloud Storage SDK)
