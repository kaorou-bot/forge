using System;
using System.Threading;
// Controlled substitute only under the test directory's synthetic SystemRoot.
class FakeProcessQuery {
    static int Main(string[] args) {
        string pidLog=Environment.GetEnvironmentVariable("FORGE_TEST_PID_LOG");
        if(!String.IsNullOrEmpty(pidLog))System.IO.File.AppendAllText(pidLog,System.Diagnostics.Process.GetCurrentProcess().Id+"\n");
        switch(Environment.GetEnvironmentVariable("FORGE_TEST_QUERY_MODE")) {
            case "nonzero": Console.WriteLine("[]"); return 7;
            case "malformed": Console.WriteLine("not-json"); return 0;
            case "opaque": Console.WriteLine("[{\"ProcessId\":999999,\"ExecutablePath\":null,\"CommandLine\":null}]"); return 0;
            case "timeout": Thread.Sleep(25000); return 0;
            case "flood": for(int i=0;i<1024;i++)Console.Write(new string('x',4096)); return 0;
            default: Console.WriteLine("[]"); return 0;
        }
    }
}
