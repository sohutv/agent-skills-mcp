import sys
import unittest
from unittest.mock import MagicMock, patch

# Mock the vulpo library structure
mock_vulpo = MagicMock()
sys.modules["vulpo"] = mock_vulpo
sys.modules["vulpo.scs"] = mock_vulpo.scs
sys.modules["vulpo.scs.connection"] = mock_vulpo.scs.connection

# Now we can import the tool
import os
sys.path.append(os.path.dirname(os.path.abspath(__file__)))
import scs_tool

class TestSCSTool(unittest.TestCase):
    def setUp(self):
        # Reset mocks
        mock_vulpo.reset_mock()
        self.mock_conn_class = mock_vulpo.scs.connection.SCSConnection
        self.mock_conn_instance = self.mock_conn_class.return_value
        self.mock_bucket = self.mock_conn_instance.get_bucket.return_value
        self.mock_key = self.mock_bucket.new_key.return_value
        self.mock_get_key = self.mock_bucket.get_key.return_value

        # Make sure SCSConnection is available in the module
        scs_tool.SCSConnection = self.mock_conn_class

    def test_upload_file_explicit_path(self):
        access_key = "ak"
        secret_key = "sk"
        bucket_name = "test-bucket"
        local_path = "local.txt"
        remote_path = "remote.txt"

        scs_tool.upload_file(access_key, secret_key, bucket_name, local_path, remote_path)

        self.mock_conn_class.assert_called_with(access_key, secret_key)
        self.mock_conn_instance.get_bucket.assert_called_with(bucket_name)
        self.mock_bucket.new_key.assert_called_with(remote_path)
        self.mock_key.set_contents_from_filename.assert_called_with(local_path)

    def test_upload_file_auto_path(self):
        access_key = "ak"
        secret_key = "sk"
        bucket_name = "test-bucket"
        local_path = "image.jpg"
        
        # We need to capture the generated key
        scs_tool.upload_file(access_key, secret_key, bucket_name, local_path)
        
        # Verify call args
        args, _ = self.mock_bucket.new_key.call_args
        generated_path = args[0]
        
        self.assertTrue(generated_path.endswith(".jpg"))
        self.assertNotEqual(generated_path, ".jpg") # Should have a UUID before it

    def test_download_file(self):
        access_key = "ak"
        secret_key = "sk"
        bucket_name = "test-bucket"
        local_path = "local.txt"
        remote_path = "remote.txt"

        # Setup get_key return value
        self.mock_get_key.get_contents_to_filename = MagicMock()

        scs_tool.download_file(access_key, secret_key, bucket_name, remote_path, local_path)

        self.mock_conn_class.assert_called_with(access_key, secret_key)
        self.mock_conn_instance.get_bucket.assert_called_with(bucket_name)
        self.mock_bucket.get_key.assert_called_with(remote_path)
        self.mock_get_key.get_contents_to_filename.assert_called_with(local_path)

if __name__ == "__main__":
    unittest.main()